package com.edgevelocity.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests for Mock Backend Controller
 */
@SpringBootTest
@AutoConfigureMockMvc
class MockApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testFastEndpoint() throws Exception {
        mockMvc.perform(get("/api/data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload").value("fast"));
    }

    @Test
    void testFastEndpointWithId() throws Exception {
        mockMvc.perform(get("/api/data").param("id", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload").value("fast"))
                .andExpect(jsonPath("$.id").value("123"));
    }

    @Test
    void testSlowEndpoint() throws Exception {
        long start = System.currentTimeMillis();
        
        mockMvc.perform(get("/api/slow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload").value("slow"));
        
        long duration = System.currentTimeMillis() - start;
        assert duration >= 200 : "Slow endpoint should take >= 200ms";
    }

    @Test
    void testEchoEndpoint() throws Exception {
        mockMvc.perform(get("/api/echo")
                        .param("key1", "value1")
                        .param("key2", "value2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.params.key1").value("value1"))
                .andExpect(jsonPath("$.params.key2").value("value2"));
    }

    @Test
    void testStatsEndpoint() throws Exception {
        mockMvc.perform(get("/api/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fastRequests").exists())
                .andExpect(jsonPath("$.slowRequests").exists());
    }
}
