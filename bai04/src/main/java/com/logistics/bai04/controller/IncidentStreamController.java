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

    /**
     * Endpoint API Stream Server-Sent Events (SSE) trả về luồng token phân tích sự cố theo thời gian thực.
     * Cấu hình header HTTP X-Accel-Buffering: no ở tầng Spring WebFlux để ngăn Nginx reverse proxy đệm dữ liệu.
     * Cấu hình tham số temp và maxTokens động cho mỗi request.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<Flux<String>> streamIncidentAnalysis(
            @RequestParam(name = "rawMessage") String rawMessage,
            @RequestParam(name = "temp", defaultValue = "0.5") Double temp,
            @RequestParam(name = "maxTokens", defaultValue = "1000") Integer maxTokens) {

        log.info("================================================================================");
        log.info(">>> INCOMING SSE STREAM REQUEST <<<");
        log.info("Raw Message: '{}'", rawMessage);
        log.info("Dynamic ChatOptions -> Temperature: {}, MaxTokens: {}", temp, maxTokens);

        // Mô phỏng luồng Streaming Tokens phân tích sự cố từ AI (OpenAiChatOptions dynamic configuration)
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

        // Tạo luồng Flux phản ứng với delay 200ms giữa các token mô phỏng SSE stream từ LLM
        Flux<String> tokenStream = Flux.fromIterable(simulatedTokens)
                .delayElements(Duration.ofMillis(200))
                .doOnNext(token -> log.info("[SSE TOKEN EMITTED] Chunk: {}", token.replace("\n", " \\n ")))
                .doOnComplete(() -> log.info(">>> SSE STREAM COMPLETED SUCCESSFULLY <<<"));

        // Thiết lập Response Header X-Accel-Buffering: no ngăn Nginx đệm luồng stream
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
