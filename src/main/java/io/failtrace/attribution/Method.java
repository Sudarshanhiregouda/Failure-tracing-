package io.failtrace.attribution;

import io.failtrace.check.Checker;
import io.failtrace.check.Flag;
import io.failtrace.trace.Lineage;
import io.failtrace.trace.Run;
import io.failtrace.trace.Step;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Ways to blame a step for a failed run, from positional baselines to lineage-aware checks. */
public enum Method {
    /** Blame the step that produced the result. A strong baseline on chat-log benchmarks. */
    LAST_STEP {
        @Override
        public Attribution attribute(Run run) {
            Step s = run.finalStep();
            return new Attribution(s.id(), s.agent(), "the step that produced the result");
        }
    },
    /** Blame the first step any agent took. */
    FIRST_STEP {
        @Override
        public Attribution attribute(Run run) {
            Step s = firstAgentStep(run);
            return new Attribution(s.id(), s.agent(), "the first agent step");
        }
    },
    /** Blame a random agent step, seeded by the run id for repeatability. */
    RANDOM {
        @Override
        public Attribution attribute(Run run) {
            List<Step> agentSteps = run.steps().stream().filter(s -> !Step.INPUT.equals(s.kind())).toList();
            if (agentSteps.isEmpty()) {
                return LAST_STEP.attribute(run).withReason("no agent steps; fell back to the last step");
            }
            Step s = agentSteps.get(new Random(run.runId().hashCode()).nextInt(agentSteps.size()));
            return new Attribution(s.id(), s.agent(), "a random agent step");
        }
    },
    /** Blame the earliest step that fails a check, wherever it is. */
    FIRST_FLAG {
        @Override
        public Attribution attribute(Run run) {
            List<Flag> flags = Checker.check(run);
            if (flags.isEmpty()) {
                return LAST_STEP.attribute(run).withReason("no step failed a check; fell back to the last step");
            }
            Flag f = flags.stream().min((a, b) -> Integer.compare(a.step(), b.step())).orElseThrow();
            Step s = run.steps().get(f.step());
            return new Attribution(s.id(), s.agent(), f.check() + ": " + f.message());
        }
    },
    /**
     * Blame the earliest step that fails a check among the steps the result depends on. Mistakes that
     * never reach the result are ignored. If no step on that path fails a check, the mistake is in a
     * decision the checks cannot judge, so blame the earliest decision on the path.
     */
    LINEAGE {
        @Override
        public Attribution attribute(Run run) {
            TreeSet<Integer> lineage = Lineage.of(run);
            Optional<Flag> first = Checker.check(run).stream()
                    .filter(f -> lineage.contains(f.step()))
                    .min((a, b) -> Integer.compare(a.step(), b.step()));
            if (first.isPresent()) {
                Step s = run.steps().get(first.get().step());
                return new Attribution(s.id(), s.agent(), first.get().check() + ": " + first.get().message());
            }
            for (int id : lineage) {
                Step s = run.steps().get(id);
                if (Step.PLAN.equals(s.kind())) {
                    return new Attribution(id, s.agent(), "no step the result depends on failed a check; "
                            + "blaming the earliest decision it depends on");
                }
            }
            Step s = lineage.stream().map(run.steps()::get).filter(x -> !Step.INPUT.equals(x.kind()))
                    .findFirst().orElse(run.finalStep());
            return new Attribution(s.id(), s.agent(), "no step the result depends on failed a check; "
                    + "blaming the earliest step it depends on");
        }
    };

    public abstract Attribution attribute(Run run);

    /** Reads a method name such as "lineage" or "last_step", with a message that lists the valid names. */
    public static Method parse(String name) {
        for (Method m : values()) {
            if (m.name().equalsIgnoreCase(name)) {
                return m;
            }
        }
        throw new IllegalArgumentException("Unknown method '" + name + "'. Use one of: "
                + Arrays.stream(values()).map(m -> m.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
    }

    private static Step firstAgentStep(Run run) {
        return run.steps().stream().filter(s -> !Step.INPUT.equals(s.kind())).findFirst()
                .orElse(run.steps().get(0));
    }
}
