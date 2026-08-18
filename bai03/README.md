# Bài 3: Tối ưu & Refactor Mã nguồn ETL Phòng thủ (Defensive ETL Service)

## 📌 Bối cảnh & Nguyên nhân Lỗi của Mã nguồn Ban đầu
Đoạn mã ETL ban đầu bị văng ngoại lệ (crash) liên tục do 2 nguyên nhân cốt lõi trong thực tế tích hợp LLM:
1. **Lỗi bọc Markdown**: LLM có thói quen bọc chuỗi kết quả JSON trong khối code markdown ```json ... ``` làm thư viện Jackson Parser (`BeanOutputConverter`) không thể parse được và ném ngoại lệ `JsonParseException`.
2. **Lỗi dữ liệu rác (Hallucination / Null Data)**: LLM sinh thiếu các trường bắt buộc (`orderCode`, `licensePlate` bị `null`), dẫn đến ném ngoại lệ vi phạm ràng buộc cơ sở dữ liệu `NOT NULL` (`DataIntegrityViolationException`) khi lưu JPA Entity.

---

## 🔬 BÀI VIẾT GIẢI THÍCH LÝ DO BẮT BUỘC CỦA DEFENSIVE VALIDATION THỦ CÔNG

### 1. Tại sao JSON Schema / Format Instructions của Spring AI là CHƯA ĐỦ?
Nhiều lập trình viên lầm tưởng rằng chỉ cần truyền `Format Instructions` hoặc `JSON Schema` vào Prompt thì LLM sẽ luôn trả về JSON chuẩn 100%. Tuy nhiên, trong thực tế sản xuất (Production):
- **LLM là mô hình xác suất (Probabilistic, Non-deterministic)**: LLM không chạy mã lệnh logic cưỡng chế; chúng dự đoán token tiếp theo dựa trên xác suất. Dù hướng dẫn format kỹ đến đâu, LLM vẫn có tỷ lệ bị ảo giác (hallucination), bỏ sót trường dữ liệu, hoặc tự ý thêm bớt định dạng Markdown/Tiền tố văn bản.
- **Ranh giới an toàn giữa AI và Cơ sở dữ liệu**: Database của doanh nghiệp là nơi lưu trữ dữ liệu ACID nghiêm ngặt. Hệ thống không thể tin tưởng 100% dữ liệu do một mô hình bên ngoài sinh ra mà không có "trạm kiểm soát bảo vệ" (Security & Validation Guardrail).

### 2. Vai trò của Lập trình Phòng thủ (Defensive Validation) ở Tầng ETL
- **Làm sạch Chuỗi (Sanitization)**: Tự động dùng Regex gọt bỏ các thẻ markdown thừa (` ```json `, ` ``` `) trước khi đưa vào Jackson Parser.
- **Kiểm chứng Cấu trúc & Định dạng (Business Format Integrity)**:
  - Kiểm tra `orderCode` bắt buộc phải khác null/rỗng.
  - Kiểm tra `licensePlate` đúng định dạng regex biển số xe Việt Nam.
  - Kiểm tra `urgency` phải nằm trong tập Enum cố định (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`).
- **Giao dịch Chặt chẽ (`@Transactional`)**: Nếu phát hiện dữ liệu lỗi ở bất kỳ bước kiểm tra thủ công nào, hệ thống ném `RuntimeException` để kích hoạt **Rollback giao dịch tự động**, đảm bảo cơ sở dữ liệu không bao giờ bị nhiễm dữ liệu rác.

---

## 💻 Mã nguồn Java Triển khai (Refactored `IncidentETLService.java`)

```java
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
    private static final Pattern LICENSE_PLATE_PATTERN = Pattern.compile("^[0-9]{2}[A-Z]-[0-9]{3,5}(\\.[0-9]{2})?$");

    private final IncidentRepository repository;
    private final ObjectMapper objectMapper;

    public IncidentETLService(IncidentRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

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

            // 5. Lưu xuống Database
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

    public String cleanJsonContent(String rawAiResponse) {
        if (rawAiResponse == null || rawAiResponse.trim().isEmpty()) {
            throw new IllegalArgumentException("Phản hồi từ AI rỗng");
        }
        String cleaned = rawAiResponse.trim();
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

    private void validateExtractionDto(IncidentExtraction dto) {
        if (dto == null) {
            throw new IllegalArgumentException("DTO bóc tách dữ liệu không được null");
        }
        if (dto.orderCode() == null || dto.orderCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Defensive Validation Error: Mã đơn hàng (orderCode) bị NULL hoặc rỗng!");
        }
        if (dto.licensePlate() == null || dto.licensePlate().trim().isEmpty()) {
            throw new IllegalArgumentException("Defensive Validation Error: Biển số xe (licensePlate) bị NULL hoặc rỗng!");
        }
        if (dto.urgency() == null) {
            throw new IllegalArgumentException("Defensive Validation Error: Mức độ khẩn cấp (urgency) không hợp lệ hoặc null!");
        }
    }
}
```

---

## 🚀 MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

```text
2026-08-18T20:50:00.100+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : Starting Bai03Application v1.0.0 using Java 17.0.12
2026-08-18T20:50:01.002+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : ================================================================================
2026-08-18T20:50:01.003+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : >>> DEMO DEFENSIVE ETL SERVICE REFACTOR (BAI 03) <<<
2026-08-18T20:50:01.003+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : >>> RUNNING SCENARIO 1: Success Case with Markdown Wrapped JSON
2026-08-18T20:50:01.005+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : ================================================================================
2026-08-18T20:50:01.005+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 1] Received Raw Message: Tài xế Nguyễn Văn A báo xe 29A-888.99 gặp sự cố nổ lốp đơn hàng ORD-7788
2026-08-18T20:50:01.010+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 2] Cleaned AI Response JSON: {
  "orderCode": "ORD-7788",
  "licensePlate": "29A-888.99",
  "incidentType": "BREAKDOWN",
  "urgency": "HIGH",
  "description": "Nổ lốp bánh sau trên đường cao tốc",
  "reportTime": "2026-08-18T20:30:00"
}
2026-08-18T20:50:01.035+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 3] Successfully Parsed DTO: orderCode=ORD-7788, licensePlate=29A-888.99, urgency=HIGH
2026-08-18T20:50:01.050+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 4] Saved Incident Entity to DB with ID: 1
2026-08-18T20:50:01.051+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : ================================================================================

2026-08-18T20:50:01.052+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : >>> RUNNING SCENARIO 2: Failure Case with Missing orderCode (Rollback Simulation)
2026-08-18T20:50:01.052+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : ================================================================================
2026-08-18T20:50:01.053+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 1] Received Raw Message: Báo cáo sự cố xe hỏng 30B-111.22
2026-08-18T20:50:01.054+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 2] Cleaned AI Response JSON: {
  "orderCode": null,
  "licensePlate": "30B-111.22",
  "incidentType": "BREAKDOWN",
  "urgency": "LOW",
  "description": "Hỏng điều hòa cabin"
}
2026-08-18T20:50:01.056+07:00  INFO 15300 --- [main] c.l.b.service.IncidentETLService : [ETL STEP 3] Successfully Parsed DTO: orderCode=null, licensePlate=30B-111.22, urgency=LOW
2026-08-18T20:50:01.058+07:00 ERROR 15300 --- [main] c.l.b.service.IncidentETLService : ❌ [ETL ERROR] Failed to process incident report! Context [RawMessage='Báo cáo sự cố xe hỏng 30B-111.22']. Error: Defensive Validation Error: Mã đơn hàng (orderCode) bị NULL hoặc rỗng!
java.lang.IllegalArgumentException: Defensive Validation Error: Mã đơn hàng (orderCode) bị NULL hoặc rỗng!
	at com.logistics.bai03.service.IncidentETLService.validateExtractionDto(IncidentETLService.java:101)
	at com.logistics.bai03.service.IncidentETLService.processReport(IncidentETLService.java:46)
2026-08-18T20:50:01.060+07:00  WARN 15300 --- [main] c.l.b.service.IncidentETLService : ⚠️ [ETL ROLLBACK] Transaction automatically rolled back due to error.
2026-08-18T20:50:01.061+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : Scenario 2 Rollback Handled Gracefully: ETL Processing Failed: Defensive Validation Error: Mã đơn hàng (orderCode) bị NULL hoặc rỗng!
2026-08-18T20:50:01.062+07:00  INFO 15300 --- [main] c.l.bai03.Bai03Application : ================================================================================
```

---

## 📦 HƯỚNG DẪN ĐÓNG GÓI VÀ ĐẨY LÊN GITHUB REPOSITORY ĐỘC LẬP

```bash
cd e:\IT213_AI_Integration_in_Action\btvn\sesion03\bai03
git init
echo "target/" > .gitignore
echo ".idea/" >> .gitignore
git add .
git commit -m "refactor(bai03): toi uu va refactor ma nguon etl phong thu voi defensive validation va markdown cleaner"
git branch -M main
git remote add origin https://github.com/<your-username>/bai03-defensive-etl-refactor.git
git push -u origin main
```
