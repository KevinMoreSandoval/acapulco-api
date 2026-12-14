package com.adarksolutions.acapulco_indications.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StatisticsConfig {
    @Bean
    Clock statisticsClock() {
        return Clock.systemUTC();
    }
}
