package io.failtrace.api;

import io.failtrace.Runs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RunControllerIT {
    @Autowired
    MockMvc mvc;

    @Test
    void ingestThenAttribute() throws Exception {
        String run = Runs.densityRun("7400000", "14341.09", "14431.09", "Pune").replace('\'', '"');
        mvc.perform(post("/api/runs").contentType(MediaType.APPLICATION_JSON).content(run))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.steps").value(8));
        mvc.perform(get("/api/runs/t1/attribution"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("lineage"))
                .andExpect(jsonPath("$.step").value(7))
                .andExpect(jsonPath("$.agent").value("Writer"))
                .andExpect(jsonPath("$.flags[0].check").value("relay"));
        mvc.perform(get("/api/runs/t1/attribution").param("method", "last_step"))
                .andExpect(jsonPath("$.step").value(7));
    }

    @Test
    void errors() throws Exception {
        mvc.perform(get("/api/runs/nope/attribution")).andExpect(status().isNotFound());
        mvc.perform(post("/api/runs").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"runId\":\"bad\",\"steps\":[{\"id\":0,\"agent\":\"A\",\"kind\":\"message\",\"inputs\":[2]}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        mvc.perform(post("/api/runs").contentType(MediaType.APPLICATION_JSON).content("{\"runId\":\"empty\",\"steps\":[]}"))
                .andExpect(status().isBadRequest());
        String run = Runs.densityRun("7400000", "14341.09", "14341.09", "Pune").replace('\'', '"').replace("t1", "t2");
        mvc.perform(post("/api/runs").contentType(MediaType.APPLICATION_JSON).content(run));
        mvc.perform(get("/api/runs/t2/attribution").param("method", "magic")).andExpect(status().isBadRequest());
    }
}
