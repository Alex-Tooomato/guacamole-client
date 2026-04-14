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

package org.apache.guacamole.tunnel.websocket.sshagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Map;
import javax.websocket.CloseReason;
import javax.websocket.Endpoint;
import javax.websocket.EndpointConfig;
import javax.websocket.MessageHandler;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpointConfig;
import org.apache.guacamole.GuacamoleException;
import org.apache.guacamole.environment.Environment;
import org.apache.guacamole.environment.LocalEnvironment;
import org.apache.guacamole.properties.IntegerGuacamoleProperty;
import org.apache.guacamole.properties.StringGuacamoleProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * WebSocket endpoint at /ssh-ws that relays JSON messages between the
 * frontend and the SSH agent's TCP JSON server. Connect messages are
 * intercepted for VPCE address translation; all other messages are
 * passed through transparently.
 */
public class SshAgentWebSocketEndpoint extends Endpoint {

    /**
     * Logger for this class.
     */
    private static final Logger logger = LoggerFactory.getLogger(SshAgentWebSocketEndpoint.class);

    /**
     * Jackson ObjectMapper for JSON parsing.
     */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * The hostname of the SSH agent server.
     */
    private static final StringGuacamoleProperty SSHAGENT_HOSTNAME = new StringGuacamoleProperty() {
        @Override
        public String getName() {
            return "sshagent-hostname";
        }
    };

    /**
     * The TCP port of the SSH agent JSON server.
     */
    private static final IntegerGuacamoleProperty SSHAGENT_JSON_PORT = new IntegerGuacamoleProperty() {
        @Override
        public String getName() {
            return "sshagent-json-port";
        }
    };

    /**
     * VPCE service for address translation. Passthrough by default.
     */
    private static VPCEService vpceService = new PassthroughVPCEService();

    /**
     * Sets the VPCE service implementation.
     *
     * @param service
     *     The VPCE service to use for address translation.
     */
    public static void setVPCEService(VPCEService service) {
        vpceService = service;
    }

    /**
     * Configurator which reads agent configuration during handshake.
     */
    public static class Configurator extends ServerEndpointConfig.Configurator {

        @Override
        public void modifyHandshake(ServerEndpointConfig config,
                javax.websocket.server.HandshakeRequest request,
                javax.websocket.HandshakeResponse response) {

            super.modifyHandshake(config, request, response);

            Map<String, Object> userProperties = config.getUserProperties();

            try {
                Environment env = LocalEnvironment.getInstance();
                String hostname = env.getProperty(SSHAGENT_HOSTNAME, "localhost");
                int port = env.getProperty(SSHAGENT_JSON_PORT, 3333);
                userProperties.put("sshagent-hostname", hostname);
                userProperties.put("sshagent-json-port", port);
            }
            catch (GuacamoleException e) {
                logger.error("Failed to read SSH agent configuration", e);
            }
        }
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {

        Map<String, Object> userProperties = session.getUserProperties();

        // Copy config properties into session
        for (Map.Entry<String, Object> entry : config.getUserProperties().entrySet()) {
            userProperties.put(entry.getKey(), entry.getValue());
        }

        String hostname = (String) userProperties.getOrDefault("sshagent-hostname", "localhost");
        Integer portObj = (Integer) userProperties.get("sshagent-json-port");
        int port = portObj != null ? portObj : 3333;

        logger.info("Connecting to SSH agent at {}:{}", hostname, port);

        try {
            // Establish TCP connection to agent
            Socket tcpSocket = new Socket(hostname, port);
            tcpSocket.setSoTimeout(0);

            PrintWriter tcpWriter = new PrintWriter(
                    new OutputStreamWriter(tcpSocket.getOutputStream(), "UTF-8"), false);

            BufferedReader tcpReader = new BufferedReader(
                    new InputStreamReader(tcpSocket.getInputStream(), "UTF-8"));

            // Store TCP resources in session
            userProperties.put("sshAgentTcpSocket", tcpSocket);
            userProperties.put("sshAgentTcpWriter", tcpWriter);

            // Start TCP reader thread (agent → frontend)
            Thread readerThread = new Thread(() -> {
                try {
                    String line;
                    while ((line = tcpReader.readLine()) != null) {
                        if (session.isOpen()) {
                            session.getBasicRemote().sendText(line);
                        }
                        else {
                            break;
                        }
                    }
                }
                catch (IOException e) {
                    logger.debug("TCP reader error", e);
                }
                finally {
                    // TCP closed → close WebSocket
                    if (session.isOpen()) {
                        try {
                            session.close(new CloseReason(
                                    CloseReason.CloseCodes.NORMAL_CLOSURE,
                                    "TCP connection closed"));
                        }
                        catch (IOException e) {
                            logger.debug("Error closing WebSocket", e);
                        }
                    }
                }
            }, "SSH-Agent-TCP-Reader");
            readerThread.setDaemon(true);
            readerThread.start();

            userProperties.put("sshAgentTcpReaderThread", readerThread);

            // Register WebSocket message handler (frontend → agent)
            session.addMessageHandler(new MessageHandler.Whole<String>() {
                @Override
                public void onMessage(String message) {

                    PrintWriter writer = (PrintWriter) session.getUserProperties().get("sshAgentTcpWriter");
                    if (writer == null) {
                        logger.warn("No TCP connection for WebSocket session");
                        return;
                    }

                    try {
                        JsonNode json = MAPPER.readTree(message);
                        String type = json.has("type") ? json.get("type").asText("") : "";

                        // Intercept connect messages for VPCE translation
                        if ("connect".equals(type) && json.has("data")) {
                            ObjectNode data = (ObjectNode) json.get("data");
                            String host = data.get("host").asText();
                            int targetPort = data.get("port").asInt();

                            VPCEAddress vpceAddr = vpceService.resolveVPCE(host, targetPort);
                            data.put("host", vpceAddr.getHost());
                            data.put("port", vpceAddr.getPort());

                            logger.debug("VPCE: {}:{} → {}:{}", host, targetPort,
                                    vpceAddr.getHost(), vpceAddr.getPort());
                        }

                        // Write JSON line to TCP
                        writer.println(MAPPER.writeValueAsString(json));
                        writer.flush();

                    }
                    catch (Exception e) {
                        logger.error("Error processing WebSocket message", e);
                    }
                }
            });

            logger.info("WebSocket session connected to SSH agent at {}:{}", hostname, port);

        }
        catch (IOException e) {
            logger.error("Failed to connect to SSH agent at {}:{}", hostname, port, e);
            try {
                session.close(new CloseReason(
                        CloseReason.CloseCodes.UNEXPECTED_CONDITION,
                        "Failed to connect to agent: " + e.getMessage()));
            }
            catch (IOException closeEx) {
                logger.debug("Error closing WebSocket after connect failure", closeEx);
            }
        }
    }

    @Override
    public void onClose(Session session, CloseReason closeReason) {

        Map<String, Object> userProperties = session.getUserProperties();

        // Stop TCP reader thread
        Thread readerThread = (Thread) userProperties.get("sshAgentTcpReaderThread");
        if (readerThread != null) {
            readerThread.interrupt();
        }

        // Close TCP socket
        Socket tcpSocket = (Socket) userProperties.get("sshAgentTcpSocket");
        if (tcpSocket != null) {
            try {
                tcpSocket.close();
            }
            catch (IOException e) {
                logger.debug("Error closing TCP socket", e);
            }
        }

        logger.info("WebSocket session closed: {}", closeReason);
    }

    @Override
    public void onError(Session session, Throwable thr) {
        logger.error("WebSocket error", thr);
    }

}
