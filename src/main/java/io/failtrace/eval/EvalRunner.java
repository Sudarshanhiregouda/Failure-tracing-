package io.failtrace.eval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.failtrace.attribution.Method;
import io.failtrace.trace.Run;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Scores every attribution method on labelled runs.
 * <pre>java -jar failtrace.jar --spring.profiles.active=eval --eval.runs=datasets/injected/runs.json</pre>
 */
@Component
@Profile("eval")
public class EvalRunner implements ApplicationRunner {
    private final ObjectMapper json;

    public EvalRunner(ObjectMapper json) {
        this.json = json.copy().enable(SerializationFeature.INDENT_OUTPUT);
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<String> in = args.getOptionValues("eval.runs");
        if (in == null || in.isEmpty()) {
            throw new IllegalArgumentException("Missing --eval.runs");
        }
        List<String> outArg = args.getOptionValues("eval.out");
        Path out = Path.of(outArg == null || outArg.isEmpty() ? "eval-results.json" : outArg.get(0));
        List<Run> runs = json.readValue(Path.of(in.get(0)).toFile(), new TypeReference<>() {
        });
        runs.forEach(Run::validate);
        Map<String, Object> report = evaluate(runs);
        json.writeValue(out.toFile(), report);
        System.out.println(markdown(report));
    }

    public static Map<String, Object> evaluate(List<Run> runs) {
        Map<String, Object> methods = new LinkedHashMap<>();
        for (Method m : Method.values()) {
            Map<String, Object> groups = new LinkedHashMap<>();
            Scorer.score(m, runs).forEach((group, s) -> groups.put(group, Map.of(
                    "runs", s.runs(), "agentAccuracy", round(s.agentAccuracy()), "stepAccuracy", round(s.stepAccuracy()))));
            methods.put(m.name().toLowerCase(Locale.ROOT), groups);
        }
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("runs", runs.size());
        report.put("methods", methods);
        return report;
    }

    @SuppressWarnings("unchecked")
    static String markdown(Map<String, Object> report) {
        Map<String, Object> methods = (Map<String, Object>) report.get("methods");
        List<String> groups = List.of("all", "visible", "hidden", "with noise");
        StringBuilder sb = new StringBuilder("| Method |");
        groups.forEach(g -> sb.append(" ").append(g).append(": agent / step |"));
        sb.append("\n|---|").append("---|".repeat(groups.size())).append("\n");
        methods.forEach((name, g) -> {
            sb.append("| ").append(name).append(" |");
            for (String group : groups) {
                Map<String, Object> s = (Map<String, Object>) ((Map<String, Object>) g).get(group);
                sb.append(String.format(Locale.ROOT, " %.1f%% / %.1f%% |",
                        (double) s.get("agentAccuracy") * 100, (double) s.get("stepAccuracy") * 100));
            }
            sb.append("\n");
        });
        return sb.toString();
    }

    private static double round(double v) {
        return Math.round(v * 10000) / 10000.0;
    }
}
