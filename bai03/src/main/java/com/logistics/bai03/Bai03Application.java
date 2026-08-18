package com.logistics.bai03;

import com.logistics.bai03.service.IncidentETLService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Bai03Application {

    private static final Logger log = LoggerFactory.getLogger(Bai03Application.class);

    public static void main(String[] args) {
        SpringApplication.run(Bai03Application.class, args);
    }

    @Bean
    public CommandLineRunner demoEtlRunner(IncidentETLService etlService) {
        return args -> {
            log.info("================================================================================");
            log.info(">>> DEMO DEFENSIVE ETL SERVICE REFACTOR (BAI 03) <<<");

            // Kịch bản 1: Phản hồi AI chứa Markdown block và dữ liệu hợp lệ
            String rawMessage1 = "Tài xế Nguyễn Văn A báo xe 29A-888.99 gặp sự cố nổ lốp đơn hàng ORD-7788";
            String rawAiResponse1 = """
                    ```json
                    {
                      "orderCode": "ORD-7788",
                      "licensePlate": "29A-888.99",
                      "incidentType": "BREAKDOWN",
                      "urgency": "HIGH",
                      "description": "Nổ lốp bánh sau trên đường cao tốc",
                      "reportTime": "2026-08-18T20:30:00"
                    }
                    ```
                    """;

            log.info(">>> RUNNING SCENARIO 1: Success Case with Markdown Wrapped JSON");
            try {
                etlService.processReport(rawMessage1, rawAiResponse1);
            } catch (Exception e) {
                log.error("Scenario 1 Failed: {}", e.getMessage());
            }

            // Kịch bản 2: Phản hồi AI dữ liệu rác thiếu orderCode (Kích hoạt Defensive Validation Rollback)
            String rawMessage2 = "Báo cáo sự cố xe hỏng 30B-111.22";
            String rawAiResponse2 = """
                    ```json
                    {
                      "orderCode": null,
                      "licensePlate": "30B-111.22",
                      "incidentType": "BREAKDOWN",
                      "urgency": "LOW",
                      "description": "Hỏng điều hòa cabin"
                    }
                    ```
                    """;

            log.info(">>> RUNNING SCENARIO 2: Failure Case with Missing orderCode (Rollback Simulation)");
            try {
                etlService.processReport(rawMessage2, rawAiResponse2);
            } catch (Exception e) {
                log.info("Scenario 2 Rollback Handled Gracefully: {}", e.getMessage());
            }

            log.info("================================================================================");
        };
    }
}
