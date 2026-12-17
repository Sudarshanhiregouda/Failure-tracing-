package io.failtrace.check;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Deterministic functions that compute steps may call. Because they are deterministic, the checker
 * can re-run them on the step's inputs and compare. A real deployment registers its own.
 */
public final class Formulas {
    private static final Map<String, Function<List<Double>, Double>> REGISTRY = Map.of(
            "div", v -> v.get(0) / v.get(1),
            "growth_pct", v -> (v.get(1) - v.get(0)) / v.get(0) * 100,
            "per_million", v -> v.get(0) / (v.get(1) / 1_000_000),
            "pct", v -> v.get(0) / v.get(1) * 100);

    private Formulas() {
    }

    public static boolean known(String name) {
        return name != null && REGISTRY.containsKey(name);
    }

    public static double apply(String name, List<Double> args) {
        return REGISTRY.get(name).apply(args);
    }
}
