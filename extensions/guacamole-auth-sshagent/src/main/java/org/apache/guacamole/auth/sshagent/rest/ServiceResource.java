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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import org.apache.guacamole.auth.sshagent.service.AgentExecService;
import org.apache.guacamole.auth.sshagent.service.ExecResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * REST resource for managing systemd services on target machines via the
 * SSH agent exec API.
 */
@Path("/services")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ServiceResource {

    /**
     * Logger for this class.
     */
    private static final Logger logger = LoggerFactory.getLogger(ServiceResource.class);

    /**
     * Service name validation pattern.
     */
    private static final Pattern SERVICE_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9.@-]+$");

    /**
     * Valid service actions.
     */
    private static final Set<String> VALID_ACTIONS = new HashSet<>(
            Arrays.asList("start", "stop", "restart", "reload"));

    /**
     * Service for executing commands via the agent.
     */
    @Inject
    private AgentExecService execService;

    /**
     * Lists all systemd services on the target machine.
     */
    @GET
    public Response listServices(@QueryParam("session_id") String sessionId) {

        if (sessionId == null || sessionId.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        try {
            String cmd = "systemctl list-units --type=service --all --no-pager --no-legend";
            ExecResult result = execService.execute(sessionId, cmd);

            if (result.getCode() != 0 || result.getStdout() == null) {
                return error(Response.Status.INTERNAL_SERVER_ERROR,
                        "Failed to list services: " + (result.getError() != null ? result.getError() : "unknown error"));
            }

            List<ServiceInfo> services = new ArrayList<>();
            String[] lines = result.getStdout().split("\n");

            for (String line : lines) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }

                String[] fields = line.split("\\s+");
                if (fields.length < 4) {
                    continue;
                }

                String name = fields[0];
                if (name.endsWith(".service")) {
                    name = name.substring(0, name.length() - ".service".length());
                }

                ServiceInfo info = new ServiceInfo();
                info.setName(name);
                info.setActive(fields.length > 2 ? fields[2] : "");
                info.setSub(fields.length > 3 ? fields[3] : "");
                if (fields.length > 4) {
                    StringBuilder desc = new StringBuilder();
                    for (int i = 4; i < fields.length; i++) {
                        if (desc.length() > 0) desc.append(" ");
                        desc.append(fields[i]);
                    }
                    info.setDescription(desc.toString());
                }
                services.add(info);
            }

            Map<String, Object> response = new HashMap<>();
            response.put("services", services);
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error listing services", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Gets the status of a specific service.
     */
    @GET
    @Path("{name}")
    public Response getServiceStatus(
            @PathParam("name") String name,
            @QueryParam("session_id") String sessionId) {

        if (sessionId == null || sessionId.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (!SERVICE_NAME_PATTERN.matcher(name).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid service name");
        }

        try {
            String cmd = "systemctl show " + name + ".service --no-pager --property=ActiveState,SubState,Description";
            ExecResult result = execService.execute(sessionId, cmd);

            if (result.getStdout() == null) {
                return error(Response.Status.INTERNAL_SERVER_ERROR,
                        "Failed to query service: " + (result.getError() != null ? result.getError() : "unknown error"));
            }

            ServiceInfo info = new ServiceInfo();
            info.setName(name);

            for (String line : result.getStdout().split("\n")) {
                line = line.trim();
                if (line.startsWith("ActiveState=")) {
                    info.setActive(line.substring("ActiveState=".length()));
                }
                else if (line.startsWith("SubState=")) {
                    info.setSub(line.substring("SubState=".length()));
                }
                else if (line.startsWith("Description=")) {
                    info.setDescription(line.substring("Description=".length()));
                }
            }

            return Response.ok(info).build();

        }
        catch (Exception e) {
            logger.error("Error getting service status", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Executes an action on a specific service.
     */
    @POST
    @Path("{name}")
    public Response serviceAction(
            @PathParam("name") String name,
            ServiceActionRequest request) {

        if (request.getSessionId() == null || request.getSessionId().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (!SERVICE_NAME_PATTERN.matcher(name).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid service name");
        }

        if (request.getAction() == null || !VALID_ACTIONS.contains(request.getAction())) {
            return error(Response.Status.BAD_REQUEST,
                    "invalid action, must be one of: start, stop, restart, reload");
        }

        try {
            String cmd = "sudo systemctl " + request.getAction() + " " + name + ".service";
            ExecResult result = execService.execute(request.getSessionId(), cmd);

            Map<String, Object> response = new HashMap<>();
            response.put("message", "服务 " + name + " 已执行 " + request.getAction());
            response.put("code", result.getCode());
            response.put("output", result.getStdout() + result.getStderr());
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error executing service action", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Gets the logs for a specific service.
     */
    @GET
    @Path("{name}/logs")
    public Response getServiceLogs(
            @PathParam("name") String name,
            @QueryParam("session_id") String sessionId,
            @QueryParam("lines") String lines) {

        if (sessionId == null || sessionId.isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "session_id is required");
        }

        if (!SERVICE_NAME_PATTERN.matcher(name).matches()) {
            return error(Response.Status.BAD_REQUEST, "invalid service name");
        }

        if (lines == null || lines.isEmpty()) {
            lines = "100";
        }

        try {
            String cmd = "sudo journalctl -u " + name + ".service -n " + lines + " --no-pager";
            ExecResult result = execService.execute(sessionId, cmd);

            Map<String, String> response = new HashMap<>();
            response.put("logs", result.getStdout());
            response.put("service", name);
            return Response.ok(response).build();

        }
        catch (Exception e) {
            logger.error("Error getting service logs", e);
            return error(Response.Status.INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    /**
     * Helper to create an error response.
     */
    private Response error(Response.Status status, String message) {
        Map<String, String> err = new HashMap<>();
        err.put("error", message);
        return Response.status(status).entity(err).build();
    }

    /**
     * Request body for service actions.
     */
    public static class ServiceActionRequest {

        @JsonProperty("session_id")
        private String sessionId;

        @JsonProperty("action")
        private String action;

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
    }

    /**
     * Service information DTO.
     */
    public static class ServiceInfo {

        @JsonProperty("name")
        private String name;

        @JsonProperty("description")
        private String description;

        @JsonProperty("active")
        private String active;

        @JsonProperty("sub")
        private String sub;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getActive() { return active; }
        public void setActive(String active) { this.active = active; }
        public String getSub() { return sub; }
        public void setSub(String sub) { this.sub = sub; }
    }

}
