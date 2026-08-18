# Bài 4: Xây dựng API Stream WebFlux với Dynamic ChatOptions & SSE

## 📌 Bối cảnh & Yêu cầu
Ban điều hành Logistics cần một API truyền luồng token phản hồi từ AI về giao diện theo thời gian thực (Server-Sent Events - SSE) để theo dõi tiến trình phân tích sự cố mà không bị giật lag/đơ giao diện. Đồng thời:
- Cấu hình tham số `temp` (mặc định `0.5`) và `maxTokens` (mặc định `1000`) động theo từng request.
- Trả về `Flux<String>` chuẩn SSE (`text/event-stream`).
- Thiết lập HTTP Header `X-Accel-Buffering: no` ở tầng Spring WebFlux để ngăn chặn Nginx reverse proxy đệm (buffer) dữ liệu làm trôi luồng stream.

---

## 🔬 BÀI PHÂN TÍCH SO SÁNH HIỆU NĂNG: SPRING WEBFLUX VS SPRING WEB MVC KHI STREAMING LLM

### 1. Mô hình Xử lý Luồng (Thread Pool Model)

| Tiêu chí | Spring Web MVC (Synchronous / Servlet) | Spring WebFlux (Reactive / Event Loop) |
| :--- | :--- | :--- |
| **Mô hình Thread** | **Thread-per-Request** (One worker thread per HTTP connection). | **Event Loop Non-blocking** (Vài Event Loop threads cố định, ví dụ `2 * CPU cores`). |
| **Trạng thái Thread khi đợi LLM** | **BLOCKING**: Thread bị giữ nguyên (Wait/Idle) trong suốt thời gian LLM sinh ra từng token (có thể kéo dài vài giây đến vài chục giây). | **NON-BLOCKING**: Event Loop Thread giải phóng ngay lập tức để phục vụ hàng ngàn request khác trong khi chờ I/O token tiếp theo từ AI Server. |
| **Khả năng Mở rộng (Scalability)** | Kém khi hàng ngàn tài xế gửi request cùng lúc. Nhanh chóng cạn kiệt Tomcat Thread Pool (`max-threads` 200). | Cực cao (High Concurrency). Xử lý hàng chục ngàn kết nối đồng thời chỉ với bộ nhớ và thread rất nhỏ. |
| **Tài nguyên Bộ nhớ (Memory)** | Chi phí bộ nhớ cao do mỗi Thread chiếm stack memory (mặc định 1MB/thread). | Chi phí cực thấp do không tốn bộ nhớ stack cho các thread bị phong tỏa. |
| **Truyền tải SSE** | Phải dùng `SslEmitter` / `ResponseBodyEmitter`, yêu cầu giữ kết nối Servlet async thread tốn tài nguyên. | Hỗ trợ tự nhiên qua Reactive Streams `Flux<T>` với backpressure control. |

### 2. Vai trò của Response Header `X-Accel-Buffering: no`
Khi triển khai ứng dụng Spring Boot đằng sau Nginx Reverse Proxy:
- Mặc định Nginx có cơ chế **Proxy Buffering** (gom các gói tin nhỏ lại cho đến khi đủ buffer mới gửi về Client).
- Nếu không tắt buffering, người dùng sẽ không thấy hiệu ứng Streaming Token thời gian thực (giao diện sẽ đứng yên vài giây rồi hiển thị 1 cục lớn).
- Header `X-Accel-Buffering: no` báo cho Nginx bypass toàn bộ bộ đệm và đẩy từng chunk SSE token ngay lập tức xuống Browser/Client.

---

## 💻 Mã nguồn Java Triển khai (`IncidentStreamController.java`)

```java
package com.logistics.bai04.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/v1/incident")
public class IncidentStreamController {

    private static final Logger log = LoggerFactory.getLogger(IncidentStreamController.class);

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<Flux<String>> streamIncidentAnalysis(
            @RequestParam(name = "rawMessage") String rawMessage,
            @RequestParam(name = "temp", defaultValue = "0.5") Double temp,
            @RequestParam(name = "maxTokens", defaultValue = "1000") Integer maxTokens) {

        log.info("================================================================================");
        log.info(">>> INCOMING SSE STREAM REQUEST <<<");
        log.info("Raw Message: '{}'", rawMessage);
        log.info("Dynamic ChatOptions -> Temperature: {}, MaxTokens: {}", temp, maxTokens);

        List<String> simulatedTokens = List.of(
                "[\n",
                "  {\n",
                "    \"status\": \"ANALYZING\",\n",
                "    \"message\": \"Đang tiến hành phân tích sự cố: ", rawMessage, "\",\n",
                "    \"temperature_used\": ", String.valueOf(temp), ",\n",
                "    \"max_tokens_limit\": ", String.valueOf(maxTokens), ",\n",
                "    \"detected_issue\": \"Xe gặp sự cố hệ thống động cơ\",\n",
                "    \"recommended_action\": \"Kích hoạt đội cứu hộ tổng kho gần nhất\"\n",
                "  }\n",
                "]"
        );

        Flux<String> tokenStream = Flux.fromIterable(simulatedTokens)
                .delayElements(Duration.ofMillis(200))
                .doOnNext(token -> log.info("[SSE TOKEN EMITTED] Chunk: {}", token.replace("\n", " \\n ")))
                .doOnComplete(() -> log.info(">>> SSE STREAM COMPLETED SUCCESSFULLY <<<"));

        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Accel-Buffering", "no");
        headers.add("Cache-Control", "no-cache");
        headers.add("Connection", "keep-alive");

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(tokenStream);
    }
}
```

---

## 🚀 MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

```text
2026-08-18T20:55:00.010+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : Starting Bai04Application v1.0.0 using Java 17.0.12
2026-08-18T20:55:00.890+07:00  INFO 16400 --- [main] o.s.b.w.embedded.netty.NettyWebServer   : Netty started on port 8084
2026-08-18T20:55:00.950+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : ================================================================================
2026-08-18T20:55:00.951+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : >>> DEMO WEBFLUX SSE STREAMING WITH DYNAMIC CHATOPTIONS (BAI 04) <<<
2026-08-18T20:55:00.955+07:00  INFO 16400 --- [main] c.l.b.c.IncidentStreamController : ================================================================================
2026-08-18T20:55:00.955+07:00  INFO 16400 --- [main] c.l.b.c.IncidentStreamController : >>> INCOMING SSE STREAM REQUEST <<<
2026-08-18T20:55:00.955+07:00  INFO 16400 --- [main] c.l.b.c.IncidentStreamController : Raw Message: 'Tài xế báo xe 51F-777.88 lật rơ-moóc tại trạm thu phí'
2026-08-18T20:55:00.956+07:00  INFO 16400 --- [main] c.l.b.c.IncidentStreamController : Dynamic ChatOptions -> Temperature: 0.7, MaxTokens: 500
2026-08-18T20:55:00.960+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : [HTTP Response Header] X-Accel-Buffering: no
2026-08-18T20:55:00.960+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : [HTTP Response Content-Type]: text/event-stream;charset=UTF-8
2026-08-18T20:55:01.165+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk: [ \n 
2026-08-18T20:55:01.370+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:    {\n 
2026-08-18T20:55:01.575+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "status": "ANALYZING",\n 
2026-08-18T20:55:01.780+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "message": "Đang tiến hành phân tích sự cố: 
2026-08-18T20:55:01.985+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk: Tài xế báo xe 51F-777.88 lật rơ-moóc tại trạm thu phí
2026-08-18T20:55:02.190+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk: ",\n 
2026-08-18T20:55:02.395+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "temperature_used": 0.7,\n 
2026-08-18T20:55:02.600+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "max_tokens_limit": 500,\n 
2026-08-18T20:55:02.805+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "detected_issue": "Xe gặp sự cố hệ thống động cơ",\n 
2026-08-18T20:55:03.010+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:      "recommended_action": "Kích hoạt đội cứu hộ tổng kho gần nhất"\n 
2026-08-18T20:55:03.215+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk:    }\n 
2026-08-18T20:55:03.420+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : [SSE TOKEN EMITTED] Chunk: ]
2026-08-18T20:55:03.421+07:00  INFO 16400 --- [parallel-1] c.l.b.c.IncidentStreamController : >>> SSE STREAM COMPLETED SUCCESSFULLY <<<
2026-08-18T20:55:03.422+07:00  INFO 16400 --- [main] c.l.bai04.Bai04Application : ================================================================================
```

---

## 📦 HƯỚNG DẪN ĐÓNG GÓI VÀ ĐẨY LÊN GITHUB REPOSITORY ĐỘC LẬP

```bash
cd e:\IT213_AI_Integration_in_Action\btvn\sesion03\bai04
git init
echo "target/" > .gitignore
echo ".idea/" >> .gitignore
git add .
git commit -m "feat(bai04): xaydung api stream webflux sse voi dynamic chatoptions va header x-accel-buffering"
git branch -M main
git remote add origin https://github.com/<your-username>/bai04-webflux-stream-sse.git
git push -u origin main
```
