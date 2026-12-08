package com.karan.studysessiontracker.integration.judge;

/**
 * What happened when a program was run once.
 *
 * @param errorOutput compiler messages or the program's standard error, whichever applies
 */
public record RunResult(Status status, String stdout, String errorOutput, Integer timeMs, Integer memoryKb) {

    public enum Status {
        /** The program ran to the end and exited normally. Says nothing about whether its output is right. */
        OK,
        COMPILE_ERROR,
        RUNTIME_ERROR,
        TIME_LIMIT,
        /** The judge itself failed; not the program's fault. */
        JUDGE_ERROR
    }
}
