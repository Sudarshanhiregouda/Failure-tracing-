package io.failtrace.api;

import io.failtrace.trace.Run;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Keeps the most recent runs in memory, evicting the oldest past {@link #CAPACITY}. */
@Component
public class RunStore {
    static final int CAPACITY = 10_000;

    private final Map<String, Run> runs = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Run> eldest) {
            return size() > CAPACITY;
        }
    };

    public synchronized void put(Run run) {
        runs.put(run.runId(), run);
    }

    public synchronized Optional<Run> get(String runId) {
        return Optional.ofNullable(runs.get(runId));
    }

    public synchronized int size() {
        return runs.size();
    }
}
