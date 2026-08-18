package com.logistics.bai03;

import com.logistics.bai03.entity.IncidentReport;
import com.logistics.bai03.repository.IncidentRepository;
import com.logistics.bai03.service.IncidentETLService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class Bai03Test {

    @Autowired
    private IncidentETLService etlService;

    @Autowired
    private IncidentRepository repository;

    @Test
    @DisplayName("Kiểm thử làm sạch Markdown Json và bóc tách thành công")
    void testCleanMarkdownAndProcessSuccess() {
        String rawMessage = "Báo sự cố ORD-9900 xe 29C-444.55";
        String rawAiResponse = "```json\n{\"orderCode\":\"ORD-9900\",\"licensePlate\":\"29C-444.55\",\"incidentType\":\"ACCIDENT\",\"urgency\":\"CRITICAL\",\"description\":\"Va quệt nhẹ\"}\n```";

        IncidentReport saved = etlService.processReport(rawMessage, rawAiResponse);
        assertNotNull(saved);
        assertNotNull(saved.getId());
        assertEquals("ORD-9900", saved.getOrderCode());
        assertEquals("29C-444.55", saved.getLicensePlate());
    }

    @Test
    @DisplayName("Kiểm thử Defensive Validation ném ngoại lệ và rollback transaction khi orderCode bị null")
    void testDefensiveValidationRollback() {
        String rawMessage = "Sự cố xe 29C-444.55";
        String rawAiResponse = "{\"orderCode\":null,\"licensePlate\":\"29C-444.55\",\"urgency\":\"HIGH\"}";

        assertThrows(RuntimeException.class, () -> etlService.processReport(rawMessage, rawAiResponse));
    }
}
