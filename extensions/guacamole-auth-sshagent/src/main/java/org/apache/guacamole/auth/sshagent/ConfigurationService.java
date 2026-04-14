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

package org.apache.guacamole.auth.sshagent;

import com.google.inject.Inject;
import org.apache.guacamole.GuacamoleException;
import org.apache.guacamole.environment.Environment;
import org.apache.guacamole.properties.IntegerGuacamoleProperty;
import org.apache.guacamole.properties.StringGuacamoleProperty;

/**
 * Service for retrieving configuration information regarding the SSH Agent
 * extension from guacamole.properties.
 */
public class ConfigurationService {

    /**
     * The Guacamole server environment.
     */
    @Inject
    private Environment environment;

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
     * The HTTP port of the SSH agent web server.
     */
    private static final IntegerGuacamoleProperty SSHAGENT_HTTP_PORT = new IntegerGuacamoleProperty() {

        @Override
        public String getName() {
            return "sshagent-http-port";
        }

    };

    /**
     * Returns the hostname of the SSH agent server, as configured with the
     * "sshagent-hostname" property in guacamole.properties. Defaults to
     * "localhost" if not specified.
     *
     * @return
     *     The hostname of the SSH agent server.
     *
     * @throws GuacamoleException
     *     If guacamole.properties cannot be parsed.
     */
    public String getAgentHostname() throws GuacamoleException {
        return environment.getProperty(SSHAGENT_HOSTNAME, "localhost");
    }

    /**
     * Returns the TCP port of the SSH agent JSON server, as configured with
     * the "sshagent-json-port" property in guacamole.properties. Defaults to
     * 3333 if not specified.
     *
     * @return
     *     The TCP port of the SSH agent JSON server.
     *
     * @throws GuacamoleException
     *     If guacamole.properties cannot be parsed.
     */
    public int getAgentJsonPort() throws GuacamoleException {
        return environment.getProperty(SSHAGENT_JSON_PORT, 3333);
    }

    /**
     * Returns the HTTP port of the SSH agent web server, as configured with
     * the "sshagent-http-port" property in guacamole.properties. Defaults to
     * 2222 if not specified.
     *
     * @return
     *     The HTTP port of the SSH agent web server.
     *
     * @throws GuacamoleException
     *     If guacamole.properties cannot be parsed.
     */
    public int getAgentHttpPort() throws GuacamoleException {
        return environment.getProperty(SSHAGENT_HTTP_PORT, 2222);
    }

}
