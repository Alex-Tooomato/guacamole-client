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

package org.apache.guacamole.auth.sshagent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Inject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.apache.guacamole.GuacamoleException;
import org.apache.guacamole.auth.sshagent.ConfigurationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service for executing commands on target machines via the SSH agent's
 * HTTP /api/exec endpoint.
 */
public class AgentExecService {

    /**
     * Logger for this class.
     */
    private static final Logger logger = LoggerFactory.getLogger(AgentExecService.class);

    /**
     * Jackson ObjectMapper for JSON serialization/deserialization.
     */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Connection timeout in milliseconds (30 seconds).
     */
    private static final int CONNECT_TIMEOUT = 30000;

    /**
     * Read timeout in milliseconds (30 seconds).
     */
    private static final int READ_TIMEOUT = 30000;

    /**
     * The configuration service for reading agent connection settings.
     */
    @Inject
    private ConfigurationService configService;

    /**
     * Executes a command on the target machine associated with the given
     * session ID, via the SSH agent's HTTP /api/exec endpoint.
     *
     * @param sessionId
     *     The session ID identifying the SSH connection.
     *
     * @param command
     *     The command to execute on the target machine.
     *
     * @return
     *     The result of the command execution.
     *
     * @throws GuacamoleException
     *     If the agent is unreachable or returns an error.
     */
    public ExecResult execute(String sessionId, String command) throws GuacamoleException {

        String hostname = configService.getAgentHostname();
        int port = configService.getAgentHttpPort();

        try {
            String urlStr = "http://" + hostname + ":" + port + "/api/exec";
            URL url = new URL(urlStr);

            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setConnectTimeout(CONNECT_TIMEOUT);
            conn.setReadTimeout(READ_TIMEOUT);
            conn.setDoOutput(true);

            // Build request body
            String requestBody = MAPPER.writeValueAsString(
                    new ExecRequest(sessionId, command));

            // Send request
            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = requestBody.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            // Read response
            int responseCode = conn.getResponseCode();
            BufferedReader reader;

            if (responseCode >= 200 && responseCode < 300) {
                reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            }
            else {
                reader = new BufferedReader(
                        new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
            }

            StringBuilder response = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
            reader.close();

            // Parse response
            ExecResult result = MAPPER.readValue(response.toString(), ExecResult.class);
            return result;

        }
        catch (IOException e) {
            logger.error("Failed to call agent exec API at {}:{}: {}", hostname, port, e.getMessage());
            ExecResult errorResult = new ExecResult();
            errorResult.setCode(-1);
            errorResult.setError("Failed to reach agent: " + e.getMessage());
            return errorResult;
        }
    }

    /**
     * Request body for the agent exec API.
     */
    private static class ExecRequest {

        @com.fasterxml.jackson.annotation.JsonProperty("session_id")
        private final String sessionId;

        @com.fasterxml.jackson.annotation.JsonProperty("command")
        private final String command;

        public ExecRequest(String sessionId, String command) {
            this.sessionId = sessionId;
            this.command = command;
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getCommand() {
            return command;
        }

    }

}
