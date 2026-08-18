package com.logistics.bai05.dto;

import com.logistics.bai05.model.IncidentType;
import com.logistics.bai05.model.UrgencyLevel;

import java.time.LocalDateTime;

public record IncidentExtraction(
        String orderCode,
        String licensePlate,
        IncidentType incidentType,
        UrgencyLevel urgency,
        String description,
        LocalDateTime reportTime
) {}
