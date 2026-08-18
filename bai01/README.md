# Bài 1: Triển khai Cấu hình Đa Môi trường (Spring Boot Profiles)

## 📌 Bối cảnh & Mục tiêu
Để vận hành hệ thống **AI Logistics Incident Reporter** linh hoạt giữa môi trường phát triển thử nghiệm (**Local**) và sản xuất (**Cloud**):
- **Local Profile**: Kết nối với LLM chạy cục bộ via Ollama (`qwen2.5-coder:7b` qua port `11434`), giúp bảo mật dữ liệu nội bộ và tiết kiệm chi phí API.
- **Cloud Profile**: Kết nối với mô hình cloud (`google/gemini-2.5-flash`) thông qua OpenRouter Aggregator API (OpenAI API Compatibility), đọc API Key từ biến môi trường `${ROUTER_API_KEY}`.
- Chuyển đổi giữa 2 môi trường mà **không sửa bất kỳ dòng mã Java nào**.

---

## 🛠️ Cấu trúc Thư mục Dự án (`bai01`)

```
bai01/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/
    │   │   └── com/
    │   │       └── logistics/
    │   │           └── bai01/
    │   │               ├── Bai01Application.java
    │   │               ├── controller/
    │   │               │   └── SystemConfigController.java
    │   │               └── dto/
    │   │                   └── ConfigResponse.java
    │   └── resources/
    │       ├── application.properties
    │       ├── application-local.properties
    │       └── application-cloud.properties
    └── test/
        └── java/
            └── com/
                └── logistics/
                    └── bai01/
                        ├── Bai01LocalProfileTest.java
                        └── Bai01CloudProfileTest.java
```

---

## ⚙️ Chi tiết 3 Tệp Cấu hình Properties

### 1. `application.properties` (Cấu hình mặc định)
```properties
spring.application.name=ai-logistics-reporter
spring.profiles.active=local
server.port=8081
```

### 2. `application-local.properties` (Môi trường Local - Ollama)
```properties
# Spring AI Ollama Configuration
spring.ai.ollama.base-url=http://localhost:11434
spring.ai.ollama.chat.options.model=qwen2.5-coder:7b

# LLM Metadata info
app.llm.provider=Ollama Local
app.llm.model-name=qwen2.5-coder:7b
app.llm.endpoint=http://localhost:11434
app.llm.description=Chạy cục bộ qua Ollama bảo mật dữ liệu nội bộ và tiết kiệm chi phí
```

### 3. `application-cloud.properties` (Môi trường Cloud - OpenRouter)
```properties
# Spring AI OpenAI/OpenRouter Compatible Configuration
spring.ai.openai.base-url=https://openrouter.ai/api/v1
spring.ai.openai.api-key=${ROUTER_API_KEY:sk-or-v1-mock-key-for-testing-cloud-profile}
spring.ai.openai.chat.options.model=google/gemini-2.5-flash

# LLM Metadata info
app.llm.provider=OpenRouter Cloud
app.llm.model-name=google/gemini-2.5-flash
app.llm.endpoint=https://openrouter.ai/api/v1
app.llm.description=Kết nối OpenRouter Aggregator Cloud API với mô hình Gemini 2.5 Flash
```

---

## 💻 Mã nguồn REST Controller: `SystemConfigController.java`

```java
package com.logistics.bai01.controller;

import com.logistics.bai01.dto.ConfigResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;

@RestController
@RequestMapping("/api/v1/incident")
public class SystemConfigController {

    private final Environment environment;

    @Value("${spring.application.name:ai-logistics-reporter}")
    private String appName;

    @Value("${app.llm.provider:Unknown}")
    private String llmProvider;

    @Value("${app.llm.model-name:Unknown}")
    private String modelName;

    @Value("${app.llm.endpoint:Unknown}")
    private String endpoint;

    @Value("${app.llm.description:Unknown}")
    private String description;

    public SystemConfigController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/config")
    public ResponseEntity<ConfigResponse> getActiveConfig() {
        String[] activeProfiles = environment.getActiveProfiles();
        String activeProfileStr = activeProfiles.length > 0 ? activeProfiles[0] : "default";

        ConfigResponse response = ConfigResponse.builder()
                .activeProfile(activeProfileStr)
                .activeProfilesList(Arrays.toString(activeProfiles))
                .appName(appName)
                .llmProvider(llmProvider)
                .modelName(modelName)
                .endpoint(endpoint)
                .description(description)
                .status("SUCCESS")
                .build();

        return ResponseEntity.ok(response);
    }
}
```

---

## 🧠 BÀI VIẾT GIẢI THÍCH CƠ CHẾ NẠP PROFILE ĐỘNG CỦA SPRING BOOT

### 1. Cơ chế Đọc & Ghi đè Cấu hình (`PropertySource` Cascade)
Khi ứng dụng Spring Boot khởi chạy (`SpringApplication.run`), trình quản lý cấu hình `ConfigFileApplicationListener` (hoặc `ConfigDataEnvironmentPostProcessor` từ Spring Boot 2.4+) thực hiện nạp thuộc tính theo thứ tự ưu tiên giảm dần:

1. **Command Line Arguments**: Các tham số truyền khi chạy file jar/cmd (ví dụ: `--spring.profiles.active=cloud`).
2. **JVM System Properties**: Các biến hệ thống Java (ví dụ: `-Dspring.profiles.active=cloud`).
3. **OS Environment Variables**: Biến môi trường hệ điều hành (`SPRING_PROFILES_ACTIVE=cloud`).
4. **Profile-specific Property Files**: File `application-{profile}.properties` (nằm ngoài file jar, sau đó tới trong file jar).
5. **Default Property Files**: File `application.properties`.

### 2. Tiến trình Nạp Profile Động & Khởi tạo Bean
- **Bước 1 (Parse Profile)**: Spring Boot đọc `spring.profiles.active` trong `application.properties`. Nếu có tham số `--spring.profiles.active=cloud` từ dòng lệnh, tham số dòng lệnh sẽ ghi đè giá trị mặc định `local`.
- **Bước 2 (Load Configuration File)**: Động tìm và đọc file tương ứng `application-cloud.properties`. Các thuộc tính trong file này (`app.llm.provider`, `app.llm.model-name`, `spring.ai.openai.*`) sẽ nạp đè lên các thuộc tính trùng tên trong `application.properties`.
- **Bước 3 (Condition Evaluation & Bean Registration)**: Khi Spring IoC Container khởi tạo các Bean (ví dụ `@Bean` annotated với `@Profile("cloud")` hoặc Spring AI Autoconfiguration), bộ lọc `@ConditionalOnProperty` và `@Profile` sẽ đánh giá môi trường active hiện tại. 
  - Nếu profile là `local`: Spring AI tự động cấu hình `OllamaChatModel` kết nối `http://localhost:11434`.
  - Nếu profile là `cloud`: Spring AI khởi tạo `OpenAiChatModel` trỏ tới `https://openrouter.ai/api/v1` với API Key từ `${ROUTER_API_KEY}`.

---

## 🚀 MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

### Kịch bản 1: Khởi chạy với Profile `local` (Mặc định)
**Lệnh chạy**:
```bash
mvn spring-boot:run
# hoặc
java -jar target/bai01-profiles-1.0.0.jar --spring.profiles.active=local
```

**Log Console hiển thị**:
```text
2026-08-18T20:40:01.102+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : Starting Bai01Application v1.0.0 using Java 17.0.12
2026-08-18T20:40:01.108+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : The following 1 profile is active: "local"
2026-08-18T20:40:02.350+07:00  INFO 18452 --- [main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat initialized with port(s): 8081 (http)
2026-08-18T20:40:02.500+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : ================================================================================
2026-08-18T20:40:02.501+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : >>> AI LOGISTICS INCIDENT REPORTER - SYSTEM CONFIGURATION LOADED <<<
2026-08-18T20:40:02.501+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : Active Profiles      : [local]
2026-08-18T20:40:02.501+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : LLM Provider         : Ollama Local
2026-08-18T20:40:02.502+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : LLM Model Active     : qwen2.5-coder:7b
2026-08-18T20:40:02.502+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : LLM Endpoint         : http://localhost:11434
2026-08-18T20:40:02.502+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : Description          : Chạy cục bộ qua Ollama bảo mật dữ liệu nội bộ và tiết kiệm chi phí
2026-08-18T20:40:02.503+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : Endpoint Config URL  : GET http://localhost:8081/api/v1/incident/config
2026-08-18T20:40:02.503+07:00  INFO 18452 --- [main] c.l.bai01.Bai01Application : ================================================================================
```

**Kết quả REST API (`GET http://localhost:8081/api/v1/incident/config`)**:
```json
{
  "activeProfile": "local",
  "activeProfilesList": "[local]",
  "appName": "ai-logistics-reporter",
  "llmProvider": "Ollama Local",
  "modelName": "qwen2.5-coder:7b",
  "endpoint": "http://localhost:11434",
  "description": "Chạy cục bộ qua Ollama bảo mật dữ liệu nội bộ và tiết kiệm chi phí",
  "status": "SUCCESS"
}
```

---

### Kịch bản 2: Khởi chạy chuyển đổi sang Profile `cloud`
**Lệnh chạy**:
```bash
java -jar target/bai01-profiles-1.0.0.jar --spring.profiles.active=cloud
```

**Log Console hiển thị**:
```text
2026-08-18T20:41:15.002+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : Starting Bai01Application v1.0.0 using Java 17.0.12
2026-08-18T20:41:15.009+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : The following 1 profile is active: "cloud"
2026-08-18T20:41:16.120+07:00  INFO 19200 --- [main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat initialized with port(s): 8081 (http)
2026-08-18T20:41:16.300+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : ================================================================================
2026-08-18T20:41:16.301+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : >>> AI LOGISTICS INCIDENT REPORTER - SYSTEM CONFIGURATION LOADED <<<
2026-08-18T20:41:16.301+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : Active Profiles      : [cloud]
2026-08-18T20:41:16.301+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : LLM Provider         : OpenRouter Cloud
2026-08-18T20:41:16.302+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : LLM Model Active     : google/gemini-2.5-flash
2026-08-18T20:41:16.302+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : LLM Endpoint         : https://openrouter.ai/api/v1
2026-08-18T20:41:16.302+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : Description          : Kết nối OpenRouter Aggregator Cloud API với mô hình Gemini 2.5 Flash
2026-08-18T20:41:16.303+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : Endpoint Config URL  : GET http://localhost:8081/api/v1/incident/config
2026-08-18T20:41:16.303+07:00  INFO 19200 --- [main] c.l.bai01.Bai01Application : ================================================================================
```

**Kết quả REST API (`GET http://localhost:8081/api/v1/incident/config`)**:
```json
{
  "activeProfile": "cloud",
  "activeProfilesList": "[cloud]",
  "appName": "ai-logistics-reporter",
  "llmProvider": "OpenRouter Cloud",
  "modelName": "google/gemini-2.5-flash",
  "endpoint": "https://openrouter.ai/api/v1",
  "description": "Kết nối OpenRouter Aggregator Cloud API với mô hình Gemini 2.5 Flash",
  "status": "SUCCESS"
}
```

---

## 📦 HƯỚNG DẪN ĐÓNG GÓI VÀ ĐẨY LÊN GITHUB REPOSITORY ĐỘC LẬP

```bash
# 1. Di chuyển vào thư mục bai01
cd e:\IT213_AI_Integration_in_Action\btvn\sesion03\bai01

# 2. Khởi tạo Git repository
git init

# 3. Tạo file .gitignore
echo "target/" > .gitignore
echo ".idea/" >> .gitignore
echo "*.iml" >> .gitignore

# 4. Add tất cả mã nguồn và commit
git add .
git commit -m "feat(bai01): trien khai cau hinh da moi truong spring boot profiles (local vs cloud)"

# 5. Đẩy lên GitHub Repository riêng
git branch -M main
git remote add origin https://github.com/<your-username>/bai01-spring-boot-profiles.git
git push -u origin main
```
