package com.logistics.bai05;

import com.logistics.bai05.entity.IncidentReport;
import com.logistics.bai05.repository.IncidentRepository;
import com.logistics.bai05.service.IncidentETLService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Bai05Application {

    private static final Logger log = LoggerFactory.getLogger(Bai05Application.class);

    public static void main(String[] args) {
        SpringApplication.run(Bai05Application.class, args);
    }

    @Bean
    public CommandLineRunner demoWorkflowRunner(IncidentETLService workflowService, IncidentRepository repository) {
        return args -> {
            log.info("================================================================================");
            log.info(">>> DEMO FAULT TOLERANT EMERGENCY WORKFLOW (BAI 05) <<<");

            // Kịch bản 1: Phát thông báo thành công (Alert Success)
            String rawMessage1 = "Xe 29B-555.66 gặp tai nạn lật xe tại km 45 cao tốc Hà Nội - Hải Phòng, đơn ORD-9911";
            String rawAi1 = """
                    {
                      "orderCode": "ORD-9911",
                      "licensePlate": "29B-555.66",
                      "incidentType": "ACCIDENT",
                      "urgency": "CRITICAL",
                      "description": "Tai nạn lật xe nghiêm trọng cần cứu hộ khẩn cấp",
                      "reportTime": "2026-08-18T20:40:00"
                    }
                    """;

            log.info(">>> SCENARIO 1: SUCCESSFUL ALERT DISPATCH <<<");
            IncidentReport report1 = workflowService.processReportWorkflow(rawMessage1, rawAi1, false);
            log.info("[VERIFICATION SCENARIO 1] DB Saved Status: {}", report1.getNotificationStatus());


            // Kịch bản 2: Phát thông báo thất bại (Giả lập lỗi bận thiết bị) -> DB vẫn lưu thông tin với FAILED
            String rawMessage2 = "Báo xe 30E-888.11 cháy động cơ tại kho tổng, đơn ORD-9922";
            String rawAi2 = """
                    {
                      "orderCode": "ORD-9922",
                      "licensePlate": "30E-888.11",
                      "incidentType": "BREAKDOWN",
                      "urgency": "HIGH",
                      "description": "Cháy khoang động cơ cabin",
                      "reportTime": "2026-08-18T20:42:00"
                    }
                    """;

            log.info(">>> SCENARIO 2: ALERT SERVICE FAILURE SIMULATION (FAULT TOLERANCE TEST) <<<");
            IncidentReport report2 = workflowService.processReportWorkflow(rawMessage2, rawAi2, true);

            // Kiểm tra DB thực tế xem record 2 có còn lưu trong DB hay không
            IncidentReport dbRecord2 = repository.findById(report2.getId()).orElse(null);
            log.info("[VERIFICATION SCENARIO 2] DB Record Exists: {}", dbRecord2 != null);
            if (dbRecord2 != null) {
                log.info("[VERIFICATION SCENARIO 2] Saved OrderCode    : {}", dbRecord2.getOrderCode());
                log.info("[VERIFICATION SCENARIO 2] NotificationStatus : {}", dbRecord2.getNotificationStatus());
            }

            log.info("================================================================================");
        };
    }
}
