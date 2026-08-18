package com.logistics.bai02.dto;

import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;

import java.time.LocalDateTime;

/**
 * Java Record DTO đại diện cho dữ liệu bóc tách thô từ AI qua BeanOutputConverter.
 * Tính chất: Immutable, no-setters, thread-safe, thuần túy chứa dữ liệu truyền dẫn.
 */
public record IncidentExtraction(
        String orderCode,
        String licensePlate,
        IncidentType incidentType,
        UrgencyLevel urgency,
        String description,
        LocalDateTime reportTime
) {
    public IncidentExtraction {
        // Compact constructor hỗ trợ kiểm chứng phòng thủ cơ bản nếu cần
    }
}
