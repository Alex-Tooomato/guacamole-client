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

import javax.ws.rs.Path;

/**
 * Root REST resource exposed at /api/ext/sshagent/. Delegates to
 * sub-resources for user and service management.
 */
@Path("/")
public class SSHAgentRESTResource {

    /**
     * The user management sub-resource.
     */
    private final UserResource userResource;

    /**
     * The service management sub-resource.
     */
    private final ServiceResource serviceResource;

    /**
     * Creates a new SSHAgentRESTResource with the given sub-resources.
     *
     * @param userResource
     *     The user management resource.
     *
     * @param serviceResource
     *     The service management resource.
     */
    public SSHAgentRESTResource(UserResource userResource, ServiceResource serviceResource) {
        this.userResource = userResource;
        this.serviceResource = serviceResource;
    }

    /**
     * Returns the user management sub-resource.
     *
     * @return
     *     The UserResource instance.
     */
    @Path("users")
    public UserResource getUserResource() {
        return userResource;
    }

    /**
     * Returns the service management sub-resource.
     *
     * @return
     *     The ServiceResource instance.
     */
    @Path("services")
    public ServiceResource getServiceResource() {
        return serviceResource;
    }

}
