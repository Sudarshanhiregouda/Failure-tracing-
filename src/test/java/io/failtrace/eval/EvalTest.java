package io.failtrace.eval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.failtrace.attribution.Method;
import io.failtrace.trace.Run;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EvalTest {
    @Test
    @SuppressWarnings("unchecked")
    void benchmarkResultsHold() throws Exception {
        List<Run> runs = new ObjectMapper().readValue(new File("datasets/injected/runs.json"), new TypeReference<>() {
        });
        runs.forEach(Run::validate);
        Map<String, Scorer.Score> lineage = Scorer.score(Method.LINEAGE, runs);
        Map<String, Scorer.Score> last = Scorer.score(Method.LAST_STEP, runs);
        assertThat(lineage.get("all").runs()).isEqualTo(1000);
        assertThat(lineage.get("visible").stepAccuracy()).isEqualTo(1.0);
        assertThat(lineage.get("all").stepAccuracy()).isGreaterThan(last.get("all").stepAccuracy() + 0.5);
        assertThat(lineage).containsKeys("hidden", "fault:wrong_plan", "fault:stale_tool_data");

        Map<String, Object> report = EvalRunner.evaluate(runs);
        assertThat((Map<String, Object>) report.get("methods")).containsKeys("lineage", "first_flag", "last_step");
        assertThat(EvalRunner.markdown(report)).contains("| lineage |");
    }
}
