package io.failtrace.api;

import io.failtrace.attribution.Attribution;
import io.failtrace.attribution.Method;
import io.failtrace.check.Checker;
import io.failtrace.trace.Lineage;
import io.failtrace.trace.Run;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/runs")
public class RunController {
    private final RunStore store;

    public RunController(RunStore store) {
        this.store = store;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> ingest(@Valid @RequestBody Run run) {
        run.validate();
        store.put(run);
        return Map.of("runId", run.runId(), "steps", run.steps().size());
    }

    /** Which step and agent to blame, the checks that fired, and the steps the result depends on. */
    @GetMapping("/{runId}/attribution")
    public Map<String, Object> attribution(@PathVariable String runId,
                                           @RequestParam(defaultValue = "lineage") String method) {
        Run run = store.get(runId).orElseThrow(() -> new NoSuchElementException("Unknown run " + runId));
        Method m = Method.valueOf(method.toUpperCase(Locale.ROOT));
        Attribution a = m.attribute(run);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("runId", runId);
        out.put("method", m.name().toLowerCase(Locale.ROOT));
        out.put("step", a.step());
        out.put("agent", a.agent());
        out.put("reason", a.reason());
        out.put("flags", Checker.check(run));
        out.put("lineage", Lineage.of(run));
        return out;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}
