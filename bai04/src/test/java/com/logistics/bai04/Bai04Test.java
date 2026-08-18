package com.logistics.bai04;

import com.logistics.bai04.controller.IncidentStreamController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class Bai04Test {

    @Autowired
    private IncidentStreamController streamController;

    @Test
    @DisplayName("Kiểm thử WebFlux Stream API trả về Flux<String> SSE và Header X-Accel-Buffering: no")
    void testStreamEndpoint() {
        ResponseEntity<Flux<String>> response = streamController.streamIncidentAnalysis("Test Message", 0.3, 200);

        assertNotNull(response);
        assertEquals("no", response.getHeaders().getFirst("X-Accel-Buffering"));

        Flux<String> streamFlux = response.getBody();
        assertNotNull(streamFlux);

        StepVerifier.create(streamFlux)
                .expectNextCount(10)
                .verifyComplete();
    }
}
