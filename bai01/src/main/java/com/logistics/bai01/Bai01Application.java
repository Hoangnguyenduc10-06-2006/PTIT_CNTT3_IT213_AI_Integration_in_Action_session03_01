package com.logistics.bai01;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@SpringBootApplication
public class Bai01Application {

    private static final Logger log = LoggerFactory.getLogger(Bai01Application.class);

    public static void main(String[] args) {
        SpringApplication.run(Bai01Application.class, args);
    }

    @Bean
    public CommandLineRunner logStartupConfig(Environment env) {
        return args -> {
            log.info("================================================================================");
            log.info(">>> AI LOGISTICS INCIDENT REPORTER - SYSTEM CONFIGURATION LOADED <<<");
            log.info("Active Profiles      : {}", Arrays.toString(env.getActiveProfiles()));
            log.info("LLM Provider         : {}", env.getProperty("app.llm.provider"));
            log.info("LLM Model Active     : {}", env.getProperty("app.llm.model-name"));
            log.info("LLM Endpoint         : {}", env.getProperty("app.llm.endpoint"));
            log.info("Description          : {}", env.getProperty("app.llm.description"));
            log.info("Endpoint Config URL  : GET http://localhost:8081/api/v1/incident/config");
            log.info("================================================================================");
        };
    }
}
