package com.revocart.reporting.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/** Scheduling switch plus the Clock used for all "now" and "today" calculations (testable). */
@Configuration
@EnableScheduling
public class ReportingInfrastructureConfig {

    @Bean
    public Clock reportingClock() {
        return Clock.systemUTC();
    }

    @Bean
    public ZoneId reportZoneId(ReportingProperties properties) {
        return ZoneId.of(properties.getReportZone());
    }
}
