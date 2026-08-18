package com.logistics.bai04;

import com.logistics.bai04.controller.IncidentStreamController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.Flux;

@SpringBootApplication
public class Bai04Application {

    private static final Logger log = LoggerFactory.getLogger(Bai04Application.class);

    public static void main(String[] args) {
        SpringApplication.run(Bai04Application.class, args);
    }

    @Bean
    public CommandLineRunner demoStreamRunner(IncidentStreamController streamController) {
        return args -> {
            log.info("================================================================================");
            log.info(">>> DEMO WEBFLUX SSE STREAMING WITH DYNAMIC CHATOPTIONS (BAI 04) <<<");

            String rawMessage = "Tài xế báo xe 51F-777.88 lật rơ-moóc tại trạm thu phí";
            Double temp = 0.7;
            Integer maxTokens = 500;

            ResponseEntity<Flux<String>> response = streamController.streamIncidentAnalysis(rawMessage, temp, maxTokens);
            log.info("[HTTP Response Header] X-Accel-Buffering: {}", response.getHeaders().getFirst("X-Accel-Buffering"));
            log.info("[HTTP Response Content-Type]: {}", response.getHeaders().getContentType());

            Flux<String> streamFlux = response.getBody();
            if (streamFlux != null) {
                streamFlux.blockLast(); // Đợi hoàn tất luồng stream để in toàn bộ log minh chứng
            }

            log.info("================================================================================");
        };
    }
}
