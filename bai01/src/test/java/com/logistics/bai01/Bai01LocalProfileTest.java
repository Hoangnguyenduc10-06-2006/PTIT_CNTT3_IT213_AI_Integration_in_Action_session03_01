package com.logistics.bai01;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class Bai01LocalProfileTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testLocalProfileEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/incident/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeProfile").value("local"))
                .andExpect(jsonPath("$.modelName").value("qwen2.5-coder:7b"))
                .andExpect(jsonPath("$.llmProvider").value("Ollama Local"));
    }
}
