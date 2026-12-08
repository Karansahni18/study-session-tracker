package com.karan.studysessiontracker.integration.judge;

/**
 * Runs untrusted code in a sandbox that is NOT this application's process or machine.
 * The app never executes user code itself.
 */
public interface CodeRunner {

    boolean isConfigured();

    /**
     * Compiles and runs the source once with the given standard input.
     *
     * @throws CodeRunnerException if the sandbox cannot be reached or refuses the request
     */
    RunResult run(CodeLanguage language, String source, String stdin);
}
