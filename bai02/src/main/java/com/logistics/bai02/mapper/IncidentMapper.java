package com.logistics.bai02.mapper;

import com.logistics.bai02.dto.IncidentExtraction;
import com.logistics.bai02.entity.IncidentReport;
import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class IncidentMapper {

    /**
     * Chuyển đổi phòng thủ từ DTO thô của AI sang JPA Entity an toàn.
     * Thực hiện kiểm tra dữ liệu trước khi gán vào Entity để tránh lỗi Database.
     */
    public IncidentReport toEntity(IncidentExtraction dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Dữ liệu bóc tách DTO từ AI không được null");
        }

        // Defensive Checks
        if (dto.orderCode() == null || dto.orderCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Mã đơn hàng (orderCode) không được rỗng");
        }

        if (dto.licensePlate() == null || dto.licensePlate().trim().isEmpty()) {
            throw new IllegalArgumentException("Biển số xe (licensePlate) không được rỗng");
        }

        IncidentType type = dto.incidentType() != null ? dto.incidentType() : IncidentType.OTHER;
        UrgencyLevel urgency = dto.urgency() != null ? dto.urgency() : UrgencyLevel.MEDIUM;
        LocalDateTime reportTime = dto.reportTime() != null ? dto.reportTime() : LocalDateTime.now();

        return IncidentReport.builder()
                .orderCode(dto.orderCode().trim().toUpperCase())
                .licensePlate(dto.licensePlate().trim().toUpperCase())
                .incidentType(type)
                .urgency(urgency)
                .description(dto.description() != null ? dto.description().trim() : "")
                .reportTime(reportTime)
                .build();
    }
}
