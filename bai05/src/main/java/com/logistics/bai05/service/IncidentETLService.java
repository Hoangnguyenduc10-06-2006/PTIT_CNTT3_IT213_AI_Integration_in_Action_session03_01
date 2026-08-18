package com.logistics.bai05.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.bai05.dto.IncidentExtraction;
import com.logistics.bai05.entity.IncidentReport;
import com.logistics.bai05.model.IncidentType;
import com.logistics.bai05.model.NotificationStatus;
import com.logistics.bai05.model.UrgencyLevel;
import com.logistics.bai05.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class IncidentETLService {

    private static final Logger log = LoggerFactory.getLogger(IncidentETLService.class);

    private final IncidentRepository repository;
    private final ConsoleAlertService consoleAlertService;
    private final ObjectMapper objectMapper;

    public IncidentETLService(IncidentRepository repository,
                               ConsoleAlertService consoleAlertService,
                               ObjectMapper objectMapper) {
        this.repository = repository;
        this.consoleAlertService = consoleAlertService;
        this.objectMapper = objectMapper;
    }

    /**
     * Workflow khép kín xử lý sự cố khẩn cấp có kiến trúc Chịu lỗi & Cô lập lỗi (Fault Tolerance Architecture)
     */
    public IncidentReport processReportWorkflow(String rawMessage, String rawAiResponse, boolean simulateAlertError) {
        log.info("================================================================================");
        log.info("[WORKFLOW INIT] Received Driver Incident Report: '{}'", rawMessage);

        // -------------------------------------------------------------------------------------
        // PHASE 1: ETL Parse & Save Incident Record to DB (Transaction Isolation Phase 1)
        // -------------------------------------------------------------------------------------
        IncidentReport savedReport = saveIncidentPhase1(rawMessage, rawAiResponse);
        log.info("[PHASE 1 COMPLETE] Incident saved to DB with ID: {}, Urgency: {}, NotificationStatus: {}",
                savedReport.getId(), savedReport.getUrgency(), savedReport.getNotificationStatus());

        // -------------------------------------------------------------------------------------
        // PHASE 2: Check Urgency & Trigger Console Alert (Fault Tolerance Exception Boundary)
        // -------------------------------------------------------------------------------------
        if (savedReport.getUrgency() == UrgencyLevel.HIGH || savedReport.getUrgency() == UrgencyLevel.CRITICAL) {
            log.info("[PHASE 2 CHECK] High/Critical Urgency detected -> Triggering ConsoleAlertService...");
            try {
                // Gọi dịch vụ phát thông báo
                consoleAlertService.sendEmergencyAlert(savedReport, simulateAlertError);

                // Cập nhật trạng thái thành công
                updateNotificationStatusPhase2(savedReport.getId(), NotificationStatus.SUCCESS);
                savedReport.setNotificationStatus(NotificationStatus.SUCCESS);
                log.info("[PHASE 2 SUCCESS] Console alert dispatched successfully. Status set to SUCCESS in DB.");

            } catch (Exception e) {
                // Cô lập lỗi hoàn toàn: Ghi log chi tiết và đánh dấu FAILED trong DB
                log.error("❌ [FAULT TOLERANCE ACTIVATED] Alert Service encountered an error: {}", e.getMessage());
                log.warn("⚠️ [RECOVERY STEP] System isolates alert failure. Incident record ID {} remains intact in DB. Setting status to FAILED for manual technician audit.", savedReport.getId());

                updateNotificationStatusPhase2(savedReport.getId(), NotificationStatus.FAILED);
                savedReport.setNotificationStatus(NotificationStatus.FAILED);
            }
        } else {
            log.info("[PHASE 2 CHECK] Urgency is LOW/MEDIUM -> No Console Alert Required.");
        }

        log.info("================================================================================");
        return savedReport;
    }

    /**
     * Phase 1: Lưu thông tin sự cố ban đầu trong giao dịch riêng độc lập
     */
    @Transactional
    public IncidentReport saveIncidentPhase1(String rawMessage, String rawAiResponse) {
        try {
            String cleanedJson = cleanJsonContent(rawAiResponse);
            IncidentExtraction dto = objectMapper.readValue(cleanedJson, IncidentExtraction.class);

            NotificationStatus initialStatus = (dto.urgency() == UrgencyLevel.HIGH || dto.urgency() == UrgencyLevel.CRITICAL)
                    ? NotificationStatus.PENDING
                    : NotificationStatus.NOT_REQUIRED;

            IncidentReport entity = IncidentReport.builder()
                    .orderCode(dto.orderCode() != null ? dto.orderCode() : "UNKNOWN_ORDER")
                    .licensePlate(dto.licensePlate() != null ? dto.licensePlate() : "UNKNOWN_PLATE")
                    .incidentType(dto.incidentType() != null ? dto.incidentType() : IncidentType.OTHER)
                    .urgency(dto.urgency() != null ? dto.urgency() : UrgencyLevel.MEDIUM)
                    .description(dto.description())
                    .notificationStatus(initialStatus)
                    .reportTime(dto.reportTime() != null ? dto.reportTime() : LocalDateTime.now())
                    .build();

            return repository.save(entity);
        } catch (Exception e) {
            log.error("Phase 1 Parse Error: {}", e.getMessage());
            throw new RuntimeException("Failed to save incident in Phase 1: " + e.getMessage(), e);
        }
    }

    /**
     * Phase 2: Cập nhật trạng thái thông báo độc lập với propagation REQUIRES_NEW
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateNotificationStatusPhase2(Long incidentId, NotificationStatus status) {
        repository.findById(incidentId).ifPresent(report -> {
            report.setNotificationStatus(status);
            repository.save(report);
        });
    }

    public String cleanJsonContent(String rawAiResponse) {
        if (rawAiResponse == null || rawAiResponse.trim().isEmpty()) return "{}";
        String cleaned = rawAiResponse.trim();
        if (cleaned.startsWith("```json")) cleaned = cleaned.substring(7);
        else if (cleaned.startsWith("```")) cleaned = cleaned.substring(3);
        if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
        return cleaned.trim();
    }
}
