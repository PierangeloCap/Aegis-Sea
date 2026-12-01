package com.aegis.vessel.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Abilita i task @Scheduled in una classe dedicata invece che
 * su @SpringBootApplication,
 * così eventuali test di slice (@WebMvcTest) non vengono influenzati dal timer.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}