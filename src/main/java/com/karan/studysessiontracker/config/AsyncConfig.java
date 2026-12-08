package com.karan.studysessiontracker.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Async (email is sent off the request thread) and @Scheduled (cleanup and reminder jobs). */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {
}
