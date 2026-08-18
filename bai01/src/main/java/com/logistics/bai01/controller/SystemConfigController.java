package com.logistics.bai01.controller;

import com.logistics.bai01.dto.ConfigResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;

@RestController
@RequestMapping("/api/v1/incident")
public class SystemConfigController {

    private final Environment environment;

    @Value("${spring.application.name:ai-logistics-reporter}")
    private String appName;

    @Value("${app.llm.provider:Unknown}")
    private String llmProvider;

    @Value("${app.llm.model-name:Unknown}")
    private String modelName;

    @Value("${app.llm.endpoint:Unknown}")
    private String endpoint;

    @Value("${app.llm.description:Unknown}")
    private String description;

    public SystemConfigController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/config")
    public ResponseEntity<ConfigResponse> getActiveConfig() {
        String[] activeProfiles = environment.getActiveProfiles();
        String activeProfileStr = activeProfiles.length > 0 ? activeProfiles[0] : "default";

        ConfigResponse response = ConfigResponse.builder()
                .activeProfile(activeProfileStr)
                .activeProfilesList(Arrays.toString(activeProfiles))
                .appName(appName)
                .llmProvider(llmProvider)
                .modelName(modelName)
                .endpoint(endpoint)
                .description(description)
                .status("SUCCESS")
                .build();

        return ResponseEntity.ok(response);
    }
}
