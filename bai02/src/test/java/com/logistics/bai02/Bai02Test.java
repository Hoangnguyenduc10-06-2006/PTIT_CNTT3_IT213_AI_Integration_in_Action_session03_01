package com.logistics.bai02;

import com.logistics.bai02.dto.IncidentExtraction;
import com.logistics.bai02.entity.IncidentReport;
import com.logistics.bai02.mapper.IncidentMapper;
import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;
import com.logistics.bai02.repository.IncidentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class Bai02Test {

    @Autowired
    private IncidentMapper mapper;

    @Autowired
    private IncidentRepository repository;

    @Test
    @DisplayName("Kiểm thử bóc tách bằng DTO và lưu vào JPA Entity thành công")
    void testDtoToEntityMappingSuccess() {
        IncidentExtraction dto = new IncidentExtraction(
                "ORD-1002",
                "51D-123.45",
                IncidentType.ACCIDENT,
                UrgencyLevel.CRITICAL,
                "Va chạm xe hàng tại nút giao",
                LocalDateTime.now()
        );

        IncidentReport entity = mapper.toEntity(dto);
        assertNotNull(entity);
        assertEquals("ORD-1002", entity.getOrderCode());

        IncidentReport saved = repository.save(entity);
        assertNotNull(saved.getId());
        assertEquals("51D-123.45", saved.getLicensePlate());
    }

    @Test
    @DisplayName("Kiểm thử lập trình phòng thủ: ném ngoại lệ khi orderCode rỗng")
    void testDefensiveValidationThrowsException() {
        IncidentExtraction dto = new IncidentExtraction(
                "",
                "51D-123.45",
                IncidentType.ACCIDENT,
                UrgencyLevel.LOW,
                "Mô tả",
                LocalDateTime.now()
        );

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> mapper.toEntity(dto)
        );
        assertTrue(ex.getMessage().contains("orderCode"));
    }
}
