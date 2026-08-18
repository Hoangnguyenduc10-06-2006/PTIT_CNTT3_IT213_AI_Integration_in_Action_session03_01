package com.logistics.bai03.dto;

import com.logistics.bai03.model.IncidentType;
import com.logistics.bai03.model.UrgencyLevel;

import java.time.LocalDateTime;

public record IncidentExtraction(
        String orderCode,
        String licensePlate,
        IncidentType incidentType,
        UrgencyLevel urgency,
        String description,
        LocalDateTime reportTime
) {}
