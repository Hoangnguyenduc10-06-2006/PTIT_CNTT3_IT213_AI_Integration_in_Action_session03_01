package com.logistics.bai02;

import com.logistics.bai02.dto.IncidentExtraction;
import com.logistics.bai02.entity.IncidentReport;
import com.logistics.bai02.mapper.IncidentMapper;
import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;
import com.logistics.bai02.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.LocalDateTime;

@SpringBootApplication
public class Bai02Application {

    private static final Logger log = LoggerFactory.getLogger(Bai02Application.class);

    public static void main(String[] args) {
        SpringApplication.run(Bai02Application.class, args);
    }

    @Bean
    public CommandLineRunner demoRunner(IncidentMapper mapper, IncidentRepository repository) {
        return args -> {
            log.info("================================================================================");
            log.info(">>> DEMO DEFENSIVE DATA STRUCTURE MAPPING (BAI 02) <<<");

            // 1. Tạo Record DTO mô phỏng kết quả bóc tách từ LLM
            IncidentExtraction dto = new IncidentExtraction(
                    "ORD-2026-8899",
                    "29A-999.88",
                    IncidentType.BREAKDOWN,
                    UrgencyLevel.HIGH,
                    "Xe bị hỏng két nước mát trên cao tốc Pháp Vân",
                    LocalDateTime.now()
            );

            log.info("[1. AI DTO Extraction Created] Record class: {}", dto.getClass().getName());
            log.info("   -> OrderCode    : {}", dto.orderCode());
            log.info("   -> LicensePlate : {}", dto.licensePlate());
            log.info("   -> IncidentType : {}", dto.incidentType());
            log.info("   -> Urgency      : {}", dto.urgency());
            log.info("   -> Description  : {}", dto.description());

            // 2. Chuyển đổi phòng thủ sang JPA Entity
            IncidentReport entity = mapper.toEntity(dto);
            log.info("[2. Defensive Mapping Completed] Entity created successfully");

            // 3. Lưu vào Database
            IncidentReport saved = repository.save(entity);
            log.info("[3. Saved to Database] JPA Entity ID: {}, CreatedAt: {}", saved.getId(), saved.getCreatedAt());
            log.info("================================================================================");
        };
    }
}
