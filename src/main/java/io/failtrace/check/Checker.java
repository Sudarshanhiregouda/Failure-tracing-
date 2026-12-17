package io.failtrace.check;

import com.fasterxml.jackson.databind.JsonNode;
import io.failtrace.trace.Run;
import io.failtrace.trace.Step;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Rule-based checks that need no LLM. Each compares a step with the steps it used:
 * <ul>
 *   <li><b>relay</b>: a message or answer that passes a number on must pass on a number it was given;</li>
 *   <li><b>arguments</b>: a tool call's arguments must match the fields its inputs decided
 *   (the plan said Pune, so the lookup must ask about Pune);</li>
 *   <li><b>recompute</b>: a compute step calling a known deterministic function must reproduce.</li>
 * </ul>
 * Decisions themselves (a plan, which metric to compute) are not checked: judging those needs a model.
 */
public final class Checker {
    /** Relayed numbers must match exactly, up to floating point noise. */
    private static final double REL_TOLERANCE = 1e-9;
    /** Computed results may be rounded to two decimals. */
    private static final double ROUNDING = 0.0051;

    private Checker() {
    }

    public static List<Flag> check(Run run) {
        List<Flag> flags = new ArrayList<>();
        for (Step s : run.steps()) {
            switch (s.kind()) {
                case Step.MESSAGE, Step.ANSWER -> relay(run, s, flags);
                case Step.TOOL -> arguments(run, s, flags);
                case Step.COMPUTE -> recompute(run, s, flags);
                default -> {
                }
            }
        }
        return flags;
    }

    private static void relay(Run run, Step s, List<Flag> flags) {
        Double value = s.value();
        if (value == null) {
            return;
        }
        List<Double> given = new ArrayList<>();
        for (int in : s.inputs()) {
            Double v = run.steps().get(in).value();
            if (v != null) {
                given.add(v);
            }
        }
        if (given.isEmpty() || given.stream().anyMatch(v -> close(v, value))) {
            return;
        }
        flags.add(new Flag(s.id(), "relay",
                "passed on " + fmt(value) + " but was given " + given.stream().map(Checker::fmt).toList()));
    }

    private static void arguments(Run run, Step s, List<Flag> flags) {
        if (s.args() == null) {
            return;
        }
        for (Iterator<Map.Entry<String, JsonNode>> it = s.args().fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> arg = it.next();
            for (int in : s.inputs()) {
                JsonNode decided = run.steps().get(in).output();
                if (decided != null && decided.has(arg.getKey())
                        && !Objects.equals(decided.get(arg.getKey()), arg.getValue())) {
                    flags.add(new Flag(s.id(), "arguments", "called " + s.name() + " with " + arg.getKey() + "="
                            + arg.getValue() + " but step " + in + " decided " + decided.get(arg.getKey())));
                }
            }
        }
    }

    private static void recompute(Run run, Step s, List<Flag> flags) {
        Double value = s.value();
        if (value == null || !Formulas.known(s.name())) {
            return;
        }
        List<Double> args = new ArrayList<>();
        for (int in : s.inputs()) {
            Double v = run.steps().get(in).value();
            if (v == null) {
                return;
            }
            args.add(v);
        }
        double expected;
        try {
            expected = Formulas.apply(s.name(), args);
        } catch (IndexOutOfBoundsException e) {
            flags.add(new Flag(s.id(), "recompute", s.name() + " got " + args.size() + " inputs"));
            return;
        }
        if (Double.isFinite(expected) && Math.abs(expected - value) > ROUNDING + REL_TOLERANCE * Math.abs(expected)) {
            flags.add(new Flag(s.id(), "recompute", s.name() + " of " + args.stream().map(Checker::fmt).toList()
                    + " is " + fmt(expected) + ", step says " + fmt(value)));
        }
    }

    static boolean close(double a, double b) {
        return Math.abs(a - b) <= REL_TOLERANCE * Math.max(1, Math.max(Math.abs(a), Math.abs(b)));
    }

    private static String fmt(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v);
    }
}
