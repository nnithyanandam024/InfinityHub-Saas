package com.infinityhub.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class InfinityHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(InfinityHubApplication.class, args);
    }
}
