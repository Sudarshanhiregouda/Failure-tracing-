package io.failtrace.trace;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A recorded agent run. {@code label} is only present in benchmark data: the decisive step and agent.
 */
public record Run(@NotBlank @Size(max = 128) String runId,
                  String task,
                  JsonNode expected,
                  @NotEmpty @Size(max = 10_000) List<@Valid Step> steps,
                  Label label) {

    public record Label(int step, String agent, String fault, boolean visible, boolean noise) {
    }

    /** Checks that step ids are their positions and every input points to an earlier step. */
    public void validate() {
        for (int i = 0; i < steps.size(); i++) {
            Step s = steps.get(i);
            if (s.id() != i) {
                throw new IllegalArgumentException("Step at position " + i + " has id " + s.id());
            }
            for (Integer in : s.inputs()) {
                if (in == null) {
                    throw new IllegalArgumentException("Step " + i + " has a null input");
                }
                if (in < 0 || in >= i) {
                    throw new IllegalArgumentException("Step " + i + " uses step " + in + ", which is not an earlier step");
                }
            }
        }
    }

    /** The step that produced the run's result: the last answer step, or the last step. */
    public Step finalStep() {
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (Step.ANSWER.equals(steps.get(i).kind())) {
                return steps.get(i);
            }
        }
        return steps.get(steps.size() - 1);
    }
}
