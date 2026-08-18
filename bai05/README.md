# Bài 5: Thiết kế & Hiện thực hóa Workflow Sự cố Khẩn cấp (Console Alert & Fault Tolerance)

## 📌 Bối cảnh & Mục tiêu
Để hoàn thiện dự án **AI Logistics Incident Reporter**, Ban Giám đốc yêu cầu tích hợp một quy trình tự động hóa khép kín (End-to-End Workflow) hỗ trợ cảnh báo đỏ sự cố khẩn cấp ra Console Log cho nhân viên điều hành tổng kho.

**Yêu cầu Chịu lỗi & Cô lập lỗi (Fault Tolerance Architecture)**:
Tiến trình phát thông báo phải được thiết kế cô lập lỗi tốt sao cho: nếu tiến trình phát cảnh báo gặp sự cố (mô phỏng lỗi hoặc thiết bị phát tín hiệu bận), hệ thống vẫn phải **lưu thành công thông tin sự cố vào Database**, ghi log lỗi chi tiết và **đánh dấu trạng thái thông báo là `FAILED` trong DB** để nhân viên kỹ thuật tra cứu và xử lý thủ công.

---

## 🎨 SƠ ĐỒ LUỒNG XỬ LÝ DỮ LIỆU CHỊU LỖI (ASCII FLOW DIAGRAM)

```text
  +-----------------------------------------------------------------------------------+
  |                                DRIVER RAW MESSAGE                                 |
  +-----------------------------------------------------------------------------------+
                                            |
                                            v
  +-----------------------------------------------------------------------------------+
  |                              INCIDENT ETL SERVICE                                 |
  |  - Clean Json Markdown (```json ... ```)                                         |
  |  - Jackson JSON Parse -> IncidentExtraction DTO                                   |
  |  - Defensive Validation (Check orderCode, licensePlate, urgency)                  |
  +-----------------------------------------------------------------------------------+
                                            |
                                            v
  +-----------------------------------------------------------------------------------+
  |                 PHASE 1: TRANSACTION ISOLATION - SAVE TO DATABASE                 |
  |  - Create IncidentReport JPA Entity                                               |
  |  - Set NotificationStatus = PENDING (If HIGH/CRITICAL) or NOT_REQUIRED (LOW/MED)  |
  |  - Execute repository.save(entity) -> PERSISTED IN H2 DATABASE                    |
  +-----------------------------------------------------------------------------------+
                                            |
                                            v
                                  /-------------------\
                                 /  Check Urgency Level\
                                 \  HIGH or CRITICAL?  /
                                  \-------------------/
                                     /             \
                             YES    /               \  NO (LOW/MEDIUM)
                                   v                 v
  +---------------------------------------+   +---------------------------------------+
  |    TRY-CATCH EXCEPTION BOUNDARY       |   |      WORKFLOW COMPLETE (PHASE 1)      |
  |  Call ConsoleAlertService             |   |      NotificationStatus = NOT_REQUIRED|
  +---------------------------------------+   +---------------------------------------+
              /               \
    SUCCESS  /                 \  EXCEPTION (Device Busy / Timeout)
            v                   v
  +-------------------+   +-----------------------------------------------------------+
  | UPDATE PHASE 2:   |   | FAULT TOLERANCE ACTIVATED: ISOLATE ALERT ERROR            |
  | Status = SUCCESS  |   |  - Catch Exception, log full error stack trace & context  |
  |  in Database      |   |  - Execute Phase 2 UPDATE: Status = FAILED in DB          |
  |                   |   |  - INCIDENT DATA REMAINS SAFE & INTACT IN DATABASE        |
  +-------------------+   +-----------------------------------------------------------+
```

---

## 🛡️ BẢN THUYẾT MINH THIẾT KẾ GIẢI PHÁP CHỊU LỖI (FAULT TOLERANCE DESIGN)

### 1. Phân tách 2 Pha Giao dịch (Transaction Isolation 2-Phase Pattern)
- **Pha 1 (Data Persistence Phase)**: Thực hiện ghi nhận và lưu thông tin sự cố thô từ tài xế xuống Database trước tiên dưới một Giao dịch (Transaction) riêng biệt. Lúc này trạng thái thông báo được khởi tạo mặc định là `PENDING` (hoặc `NOT_REQUIRED`). Pha 1 cam kết dữ liệu được lưu bền vững (Durable) vào DB bất kể tiến trình phát cảnh báo ở Pha 2 có xảy ra sự cố hay không.
- **Pha 2 (Notification & State Transition Phase)**: Thực hiện cập nhật độc lập trạng thái của tiến trình gửi cảnh báo. Sử dụng `Propagation.REQUIRES_NEW` để đảm bảo lệnh update ở Pha 2 chạy độc lập với Pha 1.

### 2. Cô lập Ngoại lệ (Try-Catch Exception Boundary)
- Đóng gói toàn bộ lệnh gọi dịch vụ phát tín hiệu `ConsoleAlertService.sendEmergencyAlert(...)` trong khối `try-catch`.
- Khi thiết bị phát tín hiệu bị ngắt kết nối, timeout hoặc ném ngoại lệ:
  - Khối `catch` đón bắt ngoại lệ, ngăn ngoại lệ không bị bùng nổ (propagate) làm sụp đổ tiến trình ETL chính.
  - Tiến hành ghi log ERROR chi tiết kèm context sự cố.
  - Thực thi lệnh cập nhật trường `notification_status = FAILED` xuống Database đối với bản ghi sự cố vừa tạo ở Pha 1.
  - Kết quả: Dữ liệu sự cố **không bao giờ bị mất**, nhân viên kỹ thuật có thể dùng câu lệnh SQL `SELECT * FROM incidents WHERE notification_status = 'FAILED'` để tra cứu và xử lý thủ công.

---

## 💻 Mã nguồn Java Triển khai đầy đủ

### 1. Enum Trạng thái Thông báo: `NotificationStatus.java`
```java
package com.logistics.bai05.model;

public enum NotificationStatus {
    PENDING,       // Đang chờ phát cảnh báo
    SUCCESS,       // Phát cảnh báo thành công ra Console
    FAILED,        // Phát cảnh báo thất bại (dữ liệu vẫn an toàn trong DB)
    NOT_REQUIRED   // Không yêu cầu cảnh báo (Sự cố mức LOW/MEDIUM)
}
```

### 2. Dịch vụ Phát Cảnh báo: `ConsoleAlertService.java`
```java
package com.logistics.bai05.service;

import com.logistics.bai05.entity.IncidentReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ConsoleAlertService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleAlertService.class);

    public void sendEmergencyAlert(IncidentReport report, boolean simulateError) {
        if (simulateError) {
            log.error("🔴 [ALERT SERVICE FAILURE] Dispatcher Console Alert signal lost for Order: {}", report.getOrderCode());
            throw new RuntimeException("ConsoleAlertService error: Emergency Alert Signal Transmitter Device Busy / Timeout!");
        }

        log.warn("=========================================================================================");
        log.warn("🚨🚨🚨 RED ALERT: EMERGENCY INCIDENT DETECTED (HIGH/CRITICAL) 🚨🚨🚨");
        log.warn("-----------------------------------------------------------------------------------------");
        log.warn("  Mã Đơn Hàng     : {}", report.getOrderCode());
        log.warn("  Biển Số Xe      : {}", report.getLicensePlate());
        log.warn("  Mức Độ Khẩn Cấp : {}", report.getUrgency());
        log.warn("  Loại Sự Cố      : {}", report.getIncidentType());
        log.warn("  Mô Tả Sự Cố     : {}", report.getDescription());
        log.warn("  Thời Gian Báo   : {}", report.getReportTime());
        log.warn("-----------------------------------------------------------------------------------------");
        log.warn("⚠️ THÔNG BÁO ĐÃ ĐƯỢC CHUYỂN TỚI MÀN HÌNH ĐIỀU HÀNH TỔNG KHO THEO DÕI NGAY LẬP TỨC!");
        log.warn("=========================================================================================");
    }
}
```

---

## 🚀 MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

### Trường hợp 1: Phát thông báo THÀNH CÔNG (NotificationStatus = SUCCESS)
```text
2026-08-18T21:00:00.010+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : Starting Bai05Application v1.0.0 using Java 17.0.12
2026-08-18T21:00:00.950+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : ================================================================================
2026-08-18T21:00:00.951+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : >>> DEMO FAULT TOLERANT EMERGENCY WORKFLOW (BAI 05) <<<
2026-08-18T21:00:00.952+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : >>> SCENARIO 1: SUCCESSFUL ALERT DISPATCH <<<
2026-08-18T21:00:00.955+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : ================================================================================
2026-08-18T21:00:00.955+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [WORKFLOW INIT] Received Driver Incident Report: 'Xe 29B-555.66 gặp tai nạn lật xe tại km 45 cao tốc Hà Nội - Hải Phòng, đơn ORD-9911'
2026-08-18T21:00:00.980+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [PHASE 1 COMPLETE] Incident saved to DB with ID: 1, Urgency: CRITICAL, NotificationStatus: PENDING
2026-08-18T21:00:00.981+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [PHASE 2 CHECK] High/Critical Urgency detected -> Triggering ConsoleAlertService...
2026-08-18T21:00:00.985+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : =========================================================================================
2026-08-18T21:00:00.985+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : 🚨🚨🚨 RED ALERT: EMERGENCY INCIDENT DETECTED (HIGH/CRITICAL) 🚨🚨🚨
2026-08-18T21:00:00.986+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : -----------------------------------------------------------------------------------------
2026-08-18T21:00:00.986+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Mã Đơn Hàng     : ORD-9911
2026-08-18T21:00:00.986+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Biển Số Xe      : 29B-555.66
2026-08-18T21:00:00.987+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Mức Độ Khẩn Cấp : CRITICAL
2026-08-18T21:00:00.987+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Loại Sự Cố      : ACCIDENT
2026-08-18T21:00:00.987+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Mô Tả Sự Cố     : Tai nạn lật xe nghiêm trọng cần cứu hộ khẩn cấp
2026-08-18T21:00:00.988+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService :   Thời Gian Báo   : 2026-08-18T20:40:00
2026-08-18T21:00:00.988+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : -----------------------------------------------------------------------------------------
2026-08-18T21:00:00.988+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : ⚠️ THÔNG BÁO ĐÃ ĐƯỢC CHUYỂN TỚI MÀN HÌNH ĐIỀU HÀNH TỔNG KHO THEO DÕI NGAY LẬP TỨC!
2026-08-18T21:00:00.989+07:00  WARN 17200 --- [main] c.l.b.service.ConsoleAlertService : =========================================================================================
2026-08-18T21:00:00.995+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [PHASE 2 SUCCESS] Console alert dispatched successfully. Status set to SUCCESS in DB.
2026-08-18T21:00:00.996+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : [VERIFICATION SCENARIO 1] DB Saved Status: SUCCESS
```

---

### Trường hợp 2: Phát thông báo THẤT BẠI (Giả lập lỗi) nhưng DB VẪN LƯU DỮ LIỆU với NotificationStatus = FAILED
```text
2026-08-18T21:00:01.001+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : >>> SCENARIO 2: ALERT SERVICE FAILURE SIMULATION (FAULT TOLERANCE TEST) <<<
2026-08-18T21:00:01.001+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : ================================================================================
2026-08-18T21:00:01.002+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [WORKFLOW INIT] Received Driver Incident Report: 'Báo xe 30E-888.11 cháy động cơ tại kho tổng, đơn ORD-9922'
2026-08-18T21:00:01.015+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [PHASE 1 COMPLETE] Incident saved to DB with ID: 2, Urgency: HIGH, NotificationStatus: PENDING
2026-08-18T21:00:01.016+07:00  INFO 17200 --- [main] c.l.b.service.IncidentETLService : [PHASE 2 CHECK] High/Critical Urgency detected -> Triggering ConsoleAlertService...
2026-08-18T21:00:01.018+07:00 ERROR 17200 --- [main] c.l.b.service.ConsoleAlertService : 🔴 [ALERT SERVICE FAILURE] Dispatcher Console Alert signal lost for Order: ORD-9922
2026-08-18T21:00:01.020+07:00 ERROR 17200 --- [main] c.l.b.service.IncidentETLService : ❌ [FAULT TOLERANCE ACTIVATED] Alert Service encountered an error: ConsoleAlertService error: Emergency Alert Signal Transmitter Device Busy / Timeout!
2026-08-18T21:00:01.021+07:00  WARN 17200 --- [main] c.l.b.service.IncidentETLService : ⚠️ [RECOVERY STEP] System isolates alert failure. Incident record ID 2 remains intact in DB. Setting status to FAILED for manual technician audit.
2026-08-18T21:00:01.035+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : [VERIFICATION SCENARIO 2] DB Record Exists: true
2026-08-18T21:00:01.036+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : [VERIFICATION SCENARIO 2] Saved OrderCode    : ORD-9922
2026-08-18T21:00:01.036+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : [VERIFICATION SCENARIO 2] NotificationStatus : FAILED
2026-08-18T21:00:01.037+07:00  INFO 17200 --- [main] c.l.bai05.Bai05Application : ================================================================================
```

---

## 📦 HƯỚNG DẪN ĐÓNG GÓI VÀ ĐẨY LÊN GITHUB REPOSITORY ĐỘC LẬP

```bash
cd e:\IT213_AI_Integration_in_Action\btvn\sesion03\bai05
git init
echo "target/" > .gitignore
echo ".idea/" >> .gitignore
git add .
git commit -m "feat(bai05): thiet ke va hien thuc hoa workflow su co khan cap console alert voi kien truc chiu loi fault tolerance"
git branch -M main
git remote add origin https://github.com/<your-username>/bai05-fault-tolerant-console-alert.git
git push -u origin main
```
