package io.failtrace.check;

/**
 * A step whose output is inconsistent with what it was given.
 *
 * @param step     the step id
 * @param check    which check fired
 * @param message  what is wrong, in plain words
 */
public record Flag(int step, String check, String message) {
}
