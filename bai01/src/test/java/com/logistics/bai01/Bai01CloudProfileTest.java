package com.logistics.bai01;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("cloud")
class Bai01CloudProfileTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testCloudProfileEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/incident/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeProfile").value("cloud"))
                .andExpect(jsonPath("$.modelName").value("google/gemini-2.5-flash"))
                .andExpect(jsonPath("$.llmProvider").value("OpenRouter Cloud"));
    }
}
