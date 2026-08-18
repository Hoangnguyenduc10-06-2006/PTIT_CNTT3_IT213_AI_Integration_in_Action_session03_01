# Bài 2: Thiết kế Lớp Cấu trúc Dữ liệu Bóc tách Phòng thủ (Record DTO vs JPA Entity)

## 📌 Bối cảnh & Yêu cầu
Hệ thống CRM cần bóc tách các tin nhắn thô từ tài xế thành thông tin có cấu trúc. 
Bài toán đặt ra là so sánh 2 phương án thiết kế dữ liệu:
- **Phương án 1**: Bóc tách trực tiếp từ LLM (qua `BeanOutputConverter`) vào **JPA Entity** (`IncidentReport`) rồi lưu thẳng xuống Database.
- **Phương án 2**: Bóc tách từ LLM vào **Java Record DTO** (`IncidentExtraction`), thực hiện kiểm tra kiểm chứng nghiệp vụ và ánh xạ (mapping) sang **JPA Entity** (`IncidentReport`) trước khi lưu Database.

---

## 🔬 BÀI PHÂN TÍCH SO SÁNH SÂU SẮC (DEFENSIVE PROGRAMMING & JPA CONSTRAINTS)

### 1. Phân tích Phương án 1 (Bóc tách trực tiếp vào JPA Entity)
* **Ưu điểm**:
  - Viết code ngắn gọn ban đầu, giảm bớt 1 class DTO và 1 class Mapper.
* **Nhược điểm nghiêm trọng & Rủi ro**:
  1. **Vi phạm Nguyên tắc Đóng gói & Bất biến (Immutability)**: JPA Entity có các hàm Setter (`setOrderCode`, `setUrgency`...) khiến trạng thái dữ liệu có thể bị vô tình thay đổi ở bất kỳ tầng nào. Dữ liệu thô do LLM sinh ra chưa được kiểm chứng có thể xâm nhập trực tiếp vào Persistence Context của Hibernate.
  2. **Xung đột Ràng buộc JPA/Hibernate**:
     - JPA Entity bắt buộc phải có **Constructor mặc định không tham số (No-args constructor)** với phạm vi `public` hoặc `protected` để Hibernate dùng Reflection proxy hóa. Điều này cho phép tạo ra một Object Entity "rỗng" vi phạm thuộc tính `nullable = false`.
     - ID của JPA Entity thường được tự động sinh bằng `@GeneratedValue(strategy = GenerationType.IDENTITY)`. Nếu LLM parse nhầm hoặc cố tình sinh ra trường `id` trong JSON, việc binding trực tiếp sẽ gây đè giá trị Primary Key hoặc gây ngoại lệ khi lưu persistence.
     - Các trường kiểm soát kiểm toán như `createdAt`, `updatedAt` có thuộc tính `updatable = false` cũng nguy cơ bị đè bởi kết quả JSON rác từ AI.
  3. **Lỗi Ràng buộc Database Runtime (Database Constraint Violation)**: Khi LLM trả về JSON thiếu các trường `NOT NULL` (ví dụ `orderCode` null), Hibernate sẽ ném ngoại lệ `PropertyValueException` hoặc `DataIntegrityViolationException` ở thời điểm `flush()` transaction, làm crash tiến trình và rất khó khôi phục dữ liệu thô.

### 2. Phân tích Phương án 2 (Dùng Java Record DTO làm đối tượng trung gian) - **TỐI ƯU**
* **Ưu điểm vượt trội dưới góc nhìn Defensive Programming**:
  1. **Tính Bất biến Tuyệt đối (Strong Immutability & Thread Safety)**: `Java Record` tự động sinh ra các trường `private final`, không có `Setter`. Dữ liệu bóc tách từ LLM sau khi được gán vào Record DTO là hoàn toàn bất biến, ngăn chặn mọi rủi ro đột biến dữ liệu ngoài ý muốn.
  2. **Cô lập Tầng Persistence (Layer Isolation / Separation of Concerns)**: Tách biệt hoàn toàn Schema truyền tải dữ liệu từ AI (API/DTO Layer) với Schema lưu trữ dưới Database (Data Access Layer). Mọi thay đổi về bảng DB sau này không làm vỡ Hợp đồng API (API Contract) bóc tách của LLM.
  3. **Cho phép Defensive Validation Chủ động**: Giữa tầng DTO và Entity, ta chèn lớp `IncidentMapper` thực hiện kiểm chứng thủ công (Khai báo giá trị mặc định, kiểm tra format regex biển số xe, mã đơn hàng không rỗng, chuẩn hóa hoa/thường). 
  4. **An toàn với Hibernate Constraints**: Entity chỉ được khởi tạo khi dữ liệu DTO đã hoàn toàn hợp lệ. Tránh được việc lưu các Entity rác hoặc ném ngoại lệ DB không kiểm soát.

---

## 💻 Mã nguồn Java Triển khai (Phương án Tối ưu)

### 1. Java Record DTO: `IncidentExtraction.java`
```java
package com.logistics.bai02.dto;

import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;

import java.time.LocalDateTime;

/**
 * Java Record DTO đại diện cho dữ liệu bóc tách thô từ AI qua BeanOutputConverter.
 */
public record IncidentExtraction(
        String orderCode,
        String licensePlate,
        IncidentType incidentType,
        UrgencyLevel urgency,
        String description,
        LocalDateTime reportTime
) {}
```

### 2. JPA Entity: `IncidentReport.java`
```java
package com.logistics.bai02.entity;

import com.logistics.bai02.model.IncidentType;
import com.logistics.bai02.model.UrgencyLevel;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "incidents")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_code", nullable = false, length = 50)
    private String orderCode;

    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false)
    private IncidentType incidentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "urgency", nullable = false)
    private UrgencyLevel urgency;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "report_time", nullable = false)
    private LocalDateTime reportTime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        if (this.reportTime == null) {
            this.reportTime = LocalDateTime.now();
        }
    }
}
```

---

## 🚀 MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

```text
2026-08-18T20:45:10.012+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : Starting Bai02Application v1.0.0 using Java 17.0.12
2026-08-18T20:45:10.890+07:00  INFO 14210 --- [main] o.h.e.t.j.p.i.JtaPlatformInitiator      : HHH000490: Using JtaPlatform implementation: [org.hibernate.engine.transaction.jta.platform.internal.NoJtaPlatform]
2026-08-18T20:45:10.950+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : ================================================================================
2026-08-18T20:45:10.951+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : >>> DEMO DEFENSIVE DATA STRUCTURE MAPPING (BAI 02) <<<
2026-08-18T20:45:10.952+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : [1. AI DTO Extraction Created] Record class: com.logistics.bai02.dto.IncidentExtraction
2026-08-18T20:45:10.952+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application :    -> OrderCode    : ORD-2026-8899
2026-08-18T20:45:10.953+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application :    -> LicensePlate : 29A-999.88
2026-08-18T20:45:10.953+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application :    -> IncidentType : BREAKDOWN
2026-08-18T20:45:10.953+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application :    -> Urgency      : HIGH
2026-08-18T20:45:10.954+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application :    -> Description  : Xe bị hỏng két nước mát trên cao tốc Pháp Vân
2026-08-18T20:45:10.960+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : [2. Defensive Mapping Completed] Entity created successfully
2026-08-18T20:45:10.985+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : [3. Saved to Database] JPA Entity ID: 1, CreatedAt: 2026-08-18T20:45:10.978910
2026-08-18T20:45:10.986+07:00  INFO 14210 --- [main] c.l.bai02.Bai02Application : ================================================================================
```

---

## 📦 HƯỚNG DẪN ĐÓNG GÓI VÀ ĐẨY LÊN GITHUB REPOSITORY ĐỘC LẬP

```bash
cd e:\IT213_AI_Integration_in_Action\btvn\sesion03\bai02
git init
echo "target/" > .gitignore
echo ".idea/" >> .gitignore
git add .
git commit -m "feat(bai02): thiet ke lop cau truc du lieu boc tach phong thu Record DTO va JPA Entity"
git branch -M main
git remote add origin https://github.com/<your-username>/bai02-defensive-dto-jpa.git
git push -u origin main
```
