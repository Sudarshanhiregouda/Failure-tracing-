package io.failtrace.api;

import io.failtrace.Runs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.api-keys=acme:acme-test-key-0001,globex:globex-test-key-0002",
        "app.max-request-size=64KB"})
@AutoConfigureMockMvc
class RunControllerIT {
    static final String ACME = "acme-test-key-0001";
    static final String GLOBEX = "globex-test-key-0002";

    @Autowired
    MockMvc mvc;

    static MockHttpServletRequestBuilder ingest(String key, String body) {
        return post("/api/runs").header("X-API-Key", key).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static MockHttpServletRequestBuilder attribution(String key, String runId) {
        return get("/api/runs/" + runId + "/attribution").header("X-API-Key", key);
    }

    static String run(String runId) {
        return Runs.densityRun("7400000", "14341.09", "14431.09", "Pune").replace('\'', '"')
                .replace("\"t1\"", "\"" + runId + "\"");
    }

    @Test
    void ingestThenAttribute() throws Exception {
        mvc.perform(ingest(ACME, run("t1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.steps").value(8));
        mvc.perform(attribution(ACME, "t1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("lineage"))
                .andExpect(jsonPath("$.step").value(7))
                .andExpect(jsonPath("$.agent").value("Writer"))
                .andExpect(jsonPath("$.flags[0].check").value("relay"));
        mvc.perform(attribution(ACME, "t1").param("method", "last_step"))
                .andExpect(jsonPath("$.step").value(7));
    }

    @Test
    void errors() throws Exception {
        mvc.perform(attribution(ACME, "nope")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Unknown run nope"));
        mvc.perform(ingest(ACME, "{\"runId\":\"bad\",\"steps\":[{\"id\":0,\"agent\":\"A\",\"kind\":\"message\",\"inputs\":[2]}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());
        mvc.perform(ingest(ACME, "{\"runId\":\"empty\",\"steps\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(containsString("steps")));
        mvc.perform(ingest(ACME, run("t2")));
        mvc.perform(attribution(ACME, "t2").param("method", "magic"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("lineage")))
                .andExpect(jsonPath("$.detail").value(not(containsString("io.failtrace"))));
        mvc.perform(ingest(ACME, "{not json")).andExpect(status().isBadRequest());
    }

    @Test
    void nullInputIsRejectedNotCrashed() throws Exception {
        mvc.perform(ingest(ACME, "{\"runId\":\"n1\",\"steps\":[{\"id\":0,\"agent\":\"A\",\"kind\":\"input\",\"inputs\":[]},"
                        + "{\"id\":1,\"agent\":\"B\",\"kind\":\"answer\",\"inputs\":[null]}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void randomWorksOnRunWithOnlyInputSteps() throws Exception {
        mvc.perform(ingest(ACME, "{\"runId\":\"inputs-only\",\"steps\":[{\"id\":0,\"agent\":\"User\",\"kind\":\"input\",\"inputs\":[]}]}"))
                .andExpect(status().isCreated());
        mvc.perform(attribution(ACME, "inputs-only").param("method", "random"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.step").value(0));
    }

    @Test
    void requestsNeedAValidKey() throws Exception {
        mvc.perform(post("/api/runs").contentType(MediaType.APPLICATION_JSON).content(run("k1")))
                .andExpect(status().isUnauthorized());
        mvc.perform(ingest("wrong-key-wrong-key", run("k1"))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void tenantsCannotSeeOrOverwriteEachOthersRuns() throws Exception {
        mvc.perform(ingest(ACME, run("shared-id"))).andExpect(status().isCreated());
        mvc.perform(attribution(GLOBEX, "shared-id")).andExpect(status().isNotFound());
        mvc.perform(ingest(GLOBEX, run("shared-id"))).andExpect(status().isCreated());
        mvc.perform(ingest(ACME, run("shared-id"))).andExpect(status().isConflict());
    }

    @Test
    void oversizedBodyIsRejected() throws Exception {
        String big = "{\"runId\":\"big\",\"task\":\"" + "x".repeat(70_000) + "\",\"steps\":[]}";
        mvc.perform(ingest(ACME, big)).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413));
    }
}
