package com.logistics.bai05;

import com.logistics.bai05.entity.IncidentReport;
import com.logistics.bai05.model.NotificationStatus;
import com.logistics.bai05.repository.IncidentRepository;
import com.logistics.bai05.service.IncidentETLService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class Bai05Test {

    @Autowired
    private IncidentETLService workflowService;

    @Autowired
    private IncidentRepository repository;

    @Test
    @DisplayName("Kiểm thử Workflow thành công: Trạng thái thông báo SUCCESS")
    void testWorkflowSuccess() {
        String json = "{\"orderCode\":\"ORD-111\",\"licensePlate\":\"29A-111.11\",\"urgency\":\"HIGH\"}";
        IncidentReport report = workflowService.processReportWorkflow("Message 1", json, false);

        assertNotNull(report);
        assertEquals(NotificationStatus.SUCCESS, report.getNotificationStatus());
    }

    @Test
    @DisplayName("Kiểm thử Workflow chịu lỗi: Phát cảnh báo thất bại nhưng DB vẫn lưu sự cố với FAILED")
    void testWorkflowFaultToleranceFailure() {
        String json = "{\"orderCode\":\"ORD-222\",\"licensePlate\":\"29A-222.22\",\"urgency\":\"CRITICAL\"}";
        IncidentReport report = workflowService.processReportWorkflow("Message 2", json, true);

        assertNotNull(report);
        assertNotNull(report.getId());

        IncidentReport savedDb = repository.findById(report.getId()).orElse(null);
        assertNotNull(savedDb);
        assertEquals("ORD-222", savedDb.getOrderCode());
        assertEquals(NotificationStatus.FAILED, savedDb.getNotificationStatus());
    }
}
