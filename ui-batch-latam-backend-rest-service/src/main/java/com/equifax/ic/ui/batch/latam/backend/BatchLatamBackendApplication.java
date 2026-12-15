package com.equifax.ic.ui.batch.latam.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.metrics.buffering.BufferingApplicationStartup;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableConfigurationProperties
@EnableDiscoveryClient
@EnableFeignClients
@EnableScheduling
public class BatchLatamBackendApplication {

    private static final int EVENT_CAPACITY = 2048;

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(BatchLatamBackendApplication.class);
        BufferingApplicationStartup startup = new BufferingApplicationStartup(EVENT_CAPACITY);
        startup.addFilter(startupStep -> startupStep.getName().matches("spring.beans.instantiate"));
        app.setApplicationStartup(startup);
        app.run(args);
    }
}
