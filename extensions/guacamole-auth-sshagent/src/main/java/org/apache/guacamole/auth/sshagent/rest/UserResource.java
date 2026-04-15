/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.apache.guacamole.auth.sshagent.rest;

import com.google.inject.Inject;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.ws.rs.Consumes;
import javax.ws.rs.DELETE;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.apache.guacamole.auth.sshagent.service.AgentExecService;
import org.apache.guacamole.auth.sshagent.service.ExecResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * REST resource for managing Linux users on target machines via the
 * SSH agent exec API.
 */
@Path("/users")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {

    /**
     * Logger for this class.
     */
    private static final Logger logger = LoggerFactory.getLogger(UserResource.class);

    /**
     * Username validation pattern.
     */
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_-]{1,32}$");

    /**
     * Jackson ObjectMapper for JSON.
     */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Service for executing commands via the agent.
     */
    @Inject
    private AgentExecService execService;

    /**
     * Lists Linux users on the target machine.
     *
     * @param sessionId
     *     The session ID identifying the SSH connection.
     *
     * @return
     *     A response containing the list of users.
     */
    @GET
    public Response listUsers(@QueryParam("session_id") String sessionId) {

        if (sessionId == null || sessionId.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        try {
            ExecResult passwdResult = execService.execute(sessionId, "cat /etc/passwd");
            if (passwdResult.getCode() != 0 || passwdResult.getStdout() == null) {
                return error(Response.Status.INTERNAL_SERVER_ERROR,
                        "Failed to read /etc/passwd: " + (passwdResult.getError() != null ? passwdResult.getError() : "unknown error"));
            }

            ExecResult groupResult = execService.execute(sessionId, "cat /etc/group");

            List<UserInfo> users = new ArrayList<>();
            String[] lines = passwdResult.getStdout().split("\n");

            for (String line : lines) {
                String[] fields = line.split(":");
                if (fields.length < 7) {
                    continue;
                }

                int uid;
                try {
                    uid = Integer.parseInt(fields[2]);
                }
                catch (NumberFormatException e) {
                    continue;
                }

                // Only show root (uid=0) and regular users (uid>=1000)
                if (uid != 0 && uid < 1000) {
                    continue;
                }

                // Only show users with login shell
                String shell = fields[6];
                if (shell.contains("nologin") || shell.contains("false")) {
                    continue;
                }

                UserInfo user = new UserInfo();
                user.setUsername(fields[0]);
                user.setUid(uid);
                try {
                    user.setGid(Integer.parseInt(fields[3]));
                }
                catch (NumberFormatException e) {
                    user.setGid(0);
                }
                user.setHome(fields[5]);
                user.setShell(shell);

                // Parse supplementary groups
                if (groupResult.getCode() == 0 && groupResult.getStdout() != null) {
                    List<String> userGroups = new ArrayList<>();
                    for (String gline : groupResult.getStdout().split("\n")) {
                        String[] gfields = gline.split(":");
                        if (gfields.length >= 4 && gfields[3].contains(fields[0])) {
                            userGroups.add(gfields[0]);
                        }
                    }
                    user.setGroups(userGroups);
                }

                users.add(user);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("users", users);
            return Response.ok(result).build();

        }
        catch (Exception e) {
            logger.error("Error listing users", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Creates a new Linux user on the target machine.
     */
    @POST
    public Response createUser(CreateUserRequest request) {

        if (request.getSessionId() == null || request.getSessionId().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (request.getUsername() == null || !USERNAME_PATTERN.matcher(request.getUsername()).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid username: only [a-z0-9_-], 1-32 chars");
        }

        try {
            // Check sudo
            ExecResult sudoCheck = execService.execute(request.getSessionId(), "sudo -n true 2>&1");
            if (sudoCheck.getCode() != 0) {
                return error(Response.Status.FORBIDDEN, "当前用户无 sudo 权限，无法管理用户");
            }

            String shell = request.getShell();
            if (shell == null || shell.isEmpty()) {
                shell = "/bin/bash";
            }

            StringBuilder cmd = new StringBuilder();
            cmd.append("sudo useradd -m -s ").append(shell);
            if (request.getGroups() != null && !request.getGroups().isEmpty()) {
                cmd.append(" -G ").append(request.getGroups());
            }
            cmd.append(" ").append(request.getUsername());

            ExecResult result = execService.execute(request.getSessionId(), cmd.toString());
            if (result.getCode() != 0) {
                return error(Response.Status.BAD_REQUEST, result.getStdout() + result.getStderr());
            }

            // Set password if provided
            if (request.getPassword() != null && !request.getPassword().isEmpty()) {
                String pwCmd = "echo '" + request.getUsername() + ":" + request.getPassword() + "' | sudo chpasswd";
                ExecResult pwResult = execService.execute(request.getSessionId(), pwCmd);
                if (pwResult.getCode() != 0) {
                    return error(Response.Status.INTERNAL_SERVER_ERROR,
                            "user created but password setup failed: " + pwResult.getStdout());
                }
            }

            Map<String, String> response = new HashMap<>();
            response.put("message", "用户创建成功");
            response.put("username", request.getUsername());
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error creating user", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Updates an existing Linux user on the target machine.
     */
    @PUT
    public Response updateUser(UpdateUserRequest request) {

        if (request.getSessionId() == null || request.getSessionId().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (request.getUsername() == null || !USERNAME_PATTERN.matcher(request.getUsername()).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid username");
        }

        try {
            // Check sudo
            ExecResult sudoCheck = execService.execute(request.getSessionId(), "sudo -n true 2>&1");
            if (sudoCheck.getCode() != 0) {
                return error(Response.Status.FORBIDDEN, "当前用户无 sudo 权限");
            }

            // Update shell
            if (request.getShell() != null && !request.getShell().isEmpty()) {
                String cmd = "sudo usermod -s " + request.getShell() + " " + request.getUsername();
                ExecResult result = execService.execute(request.getSessionId(), cmd);
                if (result.getCode() != 0) {
                    return error(Response.Status.INTERNAL_SERVER_ERROR,
                            "failed to update shell: " + result.getStdout() + result.getStderr());
                }
            }

            // Update groups
            if (request.getGroups() != null && !request.getGroups().isEmpty()) {
                String cmd = "sudo usermod -G " + request.getGroups() + " " + request.getUsername();
                ExecResult result = execService.execute(request.getSessionId(), cmd);
                if (result.getCode() != 0) {
                    return error(Response.Status.INTERNAL_SERVER_ERROR,
                            "failed to update groups: " + result.getStdout() + result.getStderr());
                }
            }

            // Update password
            if (request.getNewPassword() != null && !request.getNewPassword().isEmpty()) {
                String cmd = "echo '" + request.getUsername() + ":" + request.getNewPassword() + "' | sudo chpasswd";
                ExecResult result = execService.execute(request.getSessionId(), cmd);
                if (result.getCode() != 0) {
                    return error(Response.Status.INTERNAL_SERVER_ERROR,
                            "failed to update password: " + result.getStdout() + result.getStderr());
                }
            }

            Map<String, String> response = new HashMap<>();
            response.put("message", "用户修改成功");
            response.put("username", request.getUsername());
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error updating user", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Deletes a Linux user from the target machine.
     */
    @DELETE
    public Response deleteUser(DeleteUserRequest request) {

        if (request.getSessionId() == null || request.getSessionId().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (request.getUsername() == null || !USERNAME_PATTERN.matcher(request.getUsername()).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid username");
        }

        try {
            // Check sudo
            ExecResult sudoCheck = execService.execute(request.getSessionId(), "sudo -n true 2>&1");
            if (sudoCheck.getCode() != 0) {
                return error(Response.Status.FORBIDDEN, "当前用户无 sudo 权限");
            }

            String cmd = "sudo userdel";
            if (request.isRemoveHome()) {
                cmd += " -r";
            }
            cmd += " " + request.getUsername();

            ExecResult result = execService.execute(request.getSessionId(), cmd);

            Map<String, String> response = new HashMap<>();
            response.put("message", "用户删除成功");
            response.put("username", request.getUsername());
            response.put("code", String.valueOf(result.getCode()));
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error deleting user", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Helper to create an error response.
     */
    private Response error(Response.Status status, String message) {
        Map<String, String> error = new HashMap<>();
        error.put("error", message);
        return Response.status(status).entity(error).build();
    }

    /**
     * Request body for creating a user.
     */
    public static class CreateUserRequest {

        @JsonProperty("session_id")
        private String sessionId;

        @JsonProperty("username")
        private String username;

        @JsonProperty("password")
        private String password;

        @JsonProperty("shell")
        private String shell;

        @JsonProperty("groups")
        private String groups;

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getShell() { return shell; }
        public void setShell(String shell) { this.shell = shell; }
        public String getGroups() { return groups; }
        public void setGroups(String groups) { this.groups = groups; }
    }

    /**
     * Request body for updating a user.
     */
    public static class UpdateUserRequest {

        @JsonProperty("session_id")
        private String sessionId;

        @JsonProperty("username")
        private String username;

        @JsonProperty("new_password")
        private String newPassword;

        @JsonProperty("shell")
        private String shell;

        @JsonProperty("groups")
        private String groups;

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getNewPassword() { return newPassword; }
        public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
        public String getShell() { return shell; }
        public void setShell(String shell) { this.shell = shell; }
        public String getGroups() { return groups; }
        public void setGroups(String groups) { this.groups = groups; }
    }

    /**
     * Request body for deleting a user.
     */
    public static class DeleteUserRequest {

        @JsonProperty("session_id")
        private String sessionId;

        @JsonProperty("username")
        private String username;

        @JsonProperty("remove_home")
        private boolean removeHome;

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public boolean isRemoveHome() { return removeHome; }
        public void setRemoveHome(boolean removeHome) { this.removeHome = removeHome; }
    }

    /**
     * User information DTO.
     */
    public static class UserInfo {

        @JsonProperty("username")
        private String username;

        @JsonProperty("uid")
        private int uid;

        @JsonProperty("gid")
        private int gid;

        @JsonProperty("home")
        private String home;

        @JsonProperty("shell")
        private String shell;

        @JsonProperty("groups")
        private List<String> groups;

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public int getUid() { return uid; }
        public void setUid(int uid) { this.uid = uid; }
        public int getGid() { return gid; }
        public void setGid(int gid) { this.gid = gid; }
        public String getHome() { return home; }
        public void setHome(String home) { this.home = home; }
        public String getShell() { return shell; }
        public void setShell(String shell) { this.shell = shell; }
        public List<String> getGroups() { return groups; }
        public void setGroups(List<String> groups) { this.groups = groups; }
    }

}
