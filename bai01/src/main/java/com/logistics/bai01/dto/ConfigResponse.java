package com.logistics.bai01.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfigResponse {
    private String activeProfile;
    private String activeProfilesList;
    private String appName;
    private String llmProvider;
    private String modelName;
    private String endpoint;
    private String description;
    private String status;
}
