package io.failtrace.trace;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * One step of an agent run, the equivalent of one span.
 *
 * @param id     position in the run, starting at 0
 * @param agent  the agent that took the step
 * @param kind   input, plan, tool, message, compute or answer
 * @param name   tool name, function name or message type
 * @param inputs ids of the earlier steps whose output this step used (span links)
 * @param output what the step produced; a number under "value" when it passes one on
 * @param args   tool call arguments, for tool steps
 */
public record Step(int id,
                   @NotBlank @Size(max = 128) String agent,
                   @NotBlank @Size(max = 32) String kind,
                   @Size(max = 256) String name,
                   @NotNull @Size(max = 1_000) List<@NotNull Integer> inputs,
                   JsonNode output,
                   JsonNode args,
                   String note) {

    public static final String INPUT = "input";
    public static final String PLAN = "plan";
    public static final String TOOL = "tool";
    public static final String MESSAGE = "message";
    public static final String COMPUTE = "compute";
    public static final String ANSWER = "answer";

    /** The number this step passes on, if any. */
    public Double value() {
        return output != null && output.has("value") && output.get("value").isNumber()
                ? output.get("value").asDouble() : null;
    }
}
