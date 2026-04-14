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

/**
 * Represents a VPCE (VPC Endpoint) address with host and port.
 */
public class VPCEAddress {

    /**
     * The VPCE hostname or IP address.
     */
    private final String host;

    /**
     * The VPCE port.
     */
    private final int port;

    /**
     * Creates a new VPCE address.
     *
     * @param host
     *     The hostname or IP address.
     *
     * @param port
     *     The port number.
     */
    public VPCEAddress(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Returns the VPCE hostname or IP address.
     *
     * @return
     *     The hostname or IP address.
     */
    public String getHost() {
        return host;
    }

    /**
     * Returns the VPCE port.
     *
     * @return
     *     The port number.
     */
    public int getPort() {
        return port;
    }

}
