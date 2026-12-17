package io.failtrace.attribution;

/**
 * Which step, and so which agent, a method blames for a failed run.
 *
 * @param step   the blamed step id
 * @param agent  the agent that took it
 * @param reason one line on why
 */
public record Attribution(int step, String agent, String reason) {
    public Attribution withReason(String newReason) {
        return new Attribution(step, agent, newReason);
    }
}
