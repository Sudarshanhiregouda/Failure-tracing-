package io.failtrace.api;

import io.failtrace.trace.Run;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the most recent runs in memory, evicting the oldest past {@link #CAPACITY}. Runs are kept
 * per tenant, so one API key can neither read nor overwrite another key's runs.
 */
@Component
public class RunStore {
    static final int CAPACITY = 10_000;

    private record Key(String tenant, String runId) {
    }

    /** A run id that the tenant already sent. Runs are immutable once stored. */
    public static class DuplicateRunException extends RuntimeException {
        DuplicateRunException(String runId) {
            super("Run " + runId + " already exists. Send a new runId for a new run.");
        }
    }

    private final Map<Key, Run> runs = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Run> eldest) {
            return size() > CAPACITY;
        }
    };

    public synchronized void put(String tenant, Run run) {
        Key key = new Key(tenant, run.runId());
        if (runs.containsKey(key)) {
            throw new DuplicateRunException(run.runId());
        }
        runs.put(key, run);
    }

    public synchronized Optional<Run> get(String tenant, String runId) {
        return Optional.ofNullable(runs.get(new Key(tenant, runId)));
    }

    public synchronized int size() {
        return runs.size();
    }
}
