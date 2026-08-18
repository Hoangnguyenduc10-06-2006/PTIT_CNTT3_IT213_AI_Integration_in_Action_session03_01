package com.logistics.bai03.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.bai03.dto.IncidentExtraction;
import com.logistics.bai03.entity.IncidentReport;
import com.logistics.bai03.model.IncidentType;
import com.logistics.bai03.model.UrgencyLevel;
import com.logistics.bai03.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class IncidentETLService {

    private static final Logger log = LoggerFactory.getLogger(IncidentETLService.class);

    // Regex kiểm tra biển số xe Việt Nam tiêu chuẩn (VD: 29A-123.45, 51D-999.88)
    private static final Pattern LICENSE_PLATE_PATTERN = Pattern.compile("^[0-9]{2}[A-Z]-[0-9]{3,5}(\\.[0-9]{2})?$");

    private final IncidentRepository repository;
    private final ObjectMapper objectMapper;

    public IncidentETLService(IncidentRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /**
     * Dịch vụ ETL xử lý tin nhắn thô từ tài xế với thiết kế Lập trình phòng thủ (Defensive ETL)
     */
    @Transactional
    public IncidentReport processReport(String rawMessage, String rawAiResponse) {
        log.info("================================================================================");
        log.info("[ETL STEP 1] Received Raw Message: {}", rawMessage);

        try {
            // 1. Làm sạch phản hồi JSON từ AI (Loại bỏ Markdown wrappers ```json ... ```)
            String cleanedJson = cleanJsonContent(rawAiResponse);
            log.info("[ETL STEP 2] Cleaned AI Response JSON: {}", cleanedJson);

            // 2. Jackson Parse từ JSON sang DTO
            IncidentExtraction dto = objectMapper.readValue(cleanedJson, IncidentExtraction.class);
            log.info("[ETL STEP 3] Successfully Parsed DTO: orderCode={}, licensePlate={}, urgency={}",
                    dto.orderCode(), dto.licensePlate(), dto.urgency());

            // 3. Thực hiện Kiểm chứng Dữ liệu Phòng thủ (Manual Defensive Validation)
            validateExtractionDto(dto);

            // 4. Ánh xạ từ DTO sang JPA Entity
            IncidentReport entity = IncidentReport.builder()
                    .orderCode(dto.orderCode().trim().toUpperCase())
                    .licensePlate(dto.licensePlate().trim().toUpperCase())
                    .incidentType(dto.incidentType() != null ? dto.incidentType() : IncidentType.OTHER)
                    .urgency(dto.urgency() != null ? dto.urgency() : UrgencyLevel.MEDIUM)
                    .description(dto.description())
                    .reportTime(dto.reportTime() != null ? dto.reportTime() : LocalDateTime.now())
                    .build();

            // 5. Lưu xuống Database dưới sự bảo vệ của @Transactional
            IncidentReport savedEntity = repository.save(entity);
            log.info("[ETL STEP 4] Saved Incident Entity to DB with ID: {}", savedEntity.getId());
            log.info("================================================================================");
            return savedEntity;

        } catch (Exception e) {
            log.error("❌ [ETL ERROR] Failed to process incident report! Context [RawMessage='{}']. Error: {}",
                    rawMessage, e.getMessage(), e);
            log.warn("⚠️ [ETL ROLLBACK] Transaction automatically rolled back due to error.");
            throw new RuntimeException("ETL Processing Failed: " + e.getMessage(), e);
        }
    }

    /**
     * Helper Regex loại bỏ markdown ```json ... ``` thừa từ phản hồi LLM
     */
    public String cleanJsonContent(String rawAiResponse) {
        if (rawAiResponse == null || rawAiResponse.trim().isEmpty()) {
            throw new IllegalArgumentException("Phản hồi từ AI rỗng");
        }

        String cleaned = rawAiResponse.trim();
        // Loại bỏ ```json ở đầu và ``` ở cuối
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }

        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }

        return cleaned.trim();
    }

    /**
     * Kiểm tra kiểm chứng dữ liệu thủ công (Defensive Validation)
     */
    private void validateExtractionDto(IncidentExtraction dto) {
        if (dto == null) {
            throw new IllegalArgumentException("DTO bóc tách dữ liệu không được null");
        }

        // Validate orderCode (Không được rỗng/null)
        if (dto.orderCode() == null || dto.orderCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Defensive Validation Error: Mã đơn hàng (orderCode) bị NULL hoặc rỗng!");
        }

        // Validate licensePlate (Không được rỗng & đúng định dạng biển số xe)
        if (dto.licensePlate() == null || dto.licensePlate().trim().isEmpty()) {
            throw new IllegalArgumentException("Defensive Validation Error: Biển số xe (licensePlate) bị NULL hoặc rỗng!");
        }

        Matcher matcher = LICENSE_PLATE_PATTERN.matcher(dto.licensePlate().trim().toUpperCase());
        if (!matcher.matches()) {
            log.warn("⚠️ Biển số xe '{}' không chuẩn định dạng Việt Nam, nhưng sẽ được chuẩn hóa", dto.licensePlate());
        }

        // Validate urgency (Phải nằm trong danh sách enum hợp lệ)
        if (dto.urgency() == null) {
            throw new IllegalArgumentException("Defensive Validation Error: Mức độ khẩn cấp (urgency) không hợp lệ hoặc null!");
        }
    }
}
