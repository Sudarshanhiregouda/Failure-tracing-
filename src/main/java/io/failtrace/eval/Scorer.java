package io.failtrace.eval;

import io.failtrace.attribution.Attribution;
import io.failtrace.attribution.Method;
import io.failtrace.trace.Run;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Agent-level and step-level accuracy, as Who&When defines them, overall and per group of runs. */
public final class Scorer {
    private Scorer() {
    }

    public record Score(int runs, int agentHits, int stepHits) {
        public double agentAccuracy() {
            return runs == 0 ? 0 : (double) agentHits / runs;
        }

        public double stepAccuracy() {
            return runs == 0 ? 0 : (double) stepHits / runs;
        }

        Score plus(boolean agent, boolean step) {
            return new Score(runs + 1, agentHits + (agent ? 1 : 0), stepHits + (step ? 1 : 0));
        }
    }

    /** Scores overall ("all"), by visibility ("visible"/"hidden") and by fault type ("fault:..."). */
    public static Map<String, Score> score(Method method, List<Run> runs) {
        Map<String, Score> out = new LinkedHashMap<>();
        Map<String, Score> faults = new TreeMap<>();
        for (Run run : runs) {
            if (run.label() == null) {
                throw new IllegalArgumentException("Run " + run.runId() + " has no label");
            }
            Attribution a = method.attribute(run);
            boolean agent = a.agent().equals(run.label().agent());
            boolean step = a.step() == run.label().step();
            out.merge("all", new Score(0, 0, 0).plus(agent, step), Scorer::sum);
            out.merge(run.label().visible() ? "visible" : "hidden", new Score(0, 0, 0).plus(agent, step), Scorer::sum);
            out.merge(run.label().noise() ? "with noise" : "no noise", new Score(0, 0, 0).plus(agent, step), Scorer::sum);
            faults.merge("fault:" + run.label().fault(), new Score(0, 0, 0).plus(agent, step), Scorer::sum);
        }
        out.putAll(faults);
        return out;
    }

    private static Score sum(Score a, Score b) {
        return new Score(a.runs() + b.runs(), a.agentHits() + b.agentHits(), a.stepHits() + b.stepHits());
    }
}
