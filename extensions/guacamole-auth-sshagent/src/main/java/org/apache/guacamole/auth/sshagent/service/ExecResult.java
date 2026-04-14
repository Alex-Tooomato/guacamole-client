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

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of executing a command on a remote machine via the agent exec API.
 */
public class ExecResult {

    /**
     * The exit code of the command.
     */
    @JsonProperty("code")
    private int code;

    /**
     * The standard output of the command.
     */
    @JsonProperty("stdout")
    private String stdout;

    /**
     * The standard error of the command.
     */
    @JsonProperty("stderr")
    private String stderr;

    /**
     * Error message if the command failed to execute.
     */
    @JsonProperty("error")
    private String error;

    /**
     * Default constructor.
     */
    public ExecResult() {
    }

    /**
     * Returns the exit code of the command.
     *
     * @return
     *     The exit code.
     */
    public int getCode() {
        return code;
    }

    /**
     * Sets the exit code of the command.
     *
     * @param code
     *     The exit code.
     */
    public void setCode(int code) {
        this.code = code;
    }

    /**
     * Returns the standard output.
     *
     * @return
     *     The standard output.
     */
    public String getStdout() {
        return stdout;
    }

    /**
     * Sets the standard output.
     *
     * @param stdout
     *     The standard output.
     */
    public void setStdout(String stdout) {
        this.stdout = stdout;
    }

    /**
     * Returns the standard error.
     *
     * @return
     *     The standard error.
     */
    public String getStderr() {
        return stderr;
    }

    /**
     * Sets the standard error.
     *
     * @param stderr
     *     The standard error.
     */
    public void setStderr(String stderr) {
        this.stderr = stderr;
    }

    /**
     * Returns the error message.
     *
     * @return
     *     The error message.
     */
    public String getError() {
        return error;
    }

    /**
     * Sets the error message.
     *
     * @param error
     *     The error message.
     */
    public void setError(String error) {
        this.error = error;
    }

}
