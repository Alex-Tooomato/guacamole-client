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

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import org.apache.guacamole.GuacamoleException;
import org.apache.guacamole.auth.sshagent.rest.SSHAgentRESTResource;
import org.apache.guacamole.auth.sshagent.rest.ServiceResource;
import org.apache.guacamole.auth.sshagent.rest.UserResource;
import org.apache.guacamole.net.auth.AbstractAuthenticatedUser;
import org.apache.guacamole.net.auth.AbstractAuthenticationProvider;
import org.apache.guacamole.net.auth.AuthenticationProvider;
import org.apache.guacamole.net.auth.AuthenticatedUser;
import org.apache.guacamole.net.auth.Credentials;
import org.apache.guacamole.net.auth.UserContext;
import org.apache.guacamole.net.auth.simple.SimpleUserContext;

/**
 * Authentication provider that allows anonymous access for SSH terminal
 * connections. No password check is performed - all users are authenticated
 * automatically.
 */
public class SSHAgentAuthenticationProvider extends AbstractAuthenticationProvider {

    /**
     * Injector which will manage the object graph of this authentication
     * provider.
     */
    private final Injector injector;

    /**
     * Anonymous AuthenticatedUser implementation that accepts all users.
     */
    private class AnonymousAuthenticatedUser extends AbstractAuthenticatedUser {

        /**
         * The credentials provided when this user was authenticated.
         */
        private final Credentials credentials;

        /**
         * Creates a new AnonymousAuthenticatedUser associated with the given
         * credentials.
         *
         * @param credentials
         *     The credentials provided by the user.
         */
        public AnonymousAuthenticatedUser(Credentials credentials) {
            this.credentials = credentials;

            String username = credentials.getUsername();
            if (username != null && !username.isEmpty()) {
                setIdentifier(username);
            }
            else {
                setIdentifier(UUID.randomUUID().toString());
            }
        }

        @Override
        public AuthenticationProvider getAuthenticationProvider() {
            return SSHAgentAuthenticationProvider.this;
        }

        @Override
        public Credentials getCredentials() {
            return credentials;
        }

        @Override
        public Set<String> getEffectiveUserGroups() {
            return Collections.emptySet();
        }

    }

    /**
     * Creates a new SSHAgentAuthenticationProvider that authenticates users
     * anonymously without password check.
     *
     * @throws GuacamoleException
     *     If an error occurs while setting up the Guice injector.
     */
    public SSHAgentAuthenticationProvider() throws GuacamoleException {
        injector = Guice.createInjector(new SSHAgentAuthenticationProviderModule(this));
    }

    @Override
    public String getIdentifier() {
        return "sshagent";
    }

    @Override
    public AuthenticatedUser authenticateUser(Credentials credentials)
            throws GuacamoleException {
        return new AnonymousAuthenticatedUser(credentials);
    }

    @Override
    public UserContext getUserContext(AuthenticatedUser authenticatedUser)
            throws GuacamoleException {

        UserResource userResource = injector.getInstance(UserResource.class);
        ServiceResource serviceResource = injector.getInstance(ServiceResource.class);
        SSHAgentRESTResource rootResource = new SSHAgentRESTResource(userResource, serviceResource);

        return new SimpleUserContext(
                this,
                authenticatedUser.getIdentifier(),
                Collections.emptyMap()
        ) {
            @Override
            public Object getResource() throws GuacamoleException {
                return rootResource;
            }
        };
    }

    /**
     * Returns the Guice injector used by this authentication provider.
     *
     * @return
     *     The Guice injector.
     */
    public Injector getInjector() {
        return injector;
    }

}
