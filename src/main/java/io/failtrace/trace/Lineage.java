package io.failtrace.trace;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.TreeSet;

/** The steps the final result depends on: the final step and everything it reaches through its inputs. */
public final class Lineage {
    private Lineage() {
    }

    public static TreeSet<Integer> of(Run run) {
        TreeSet<Integer> seen = new TreeSet<>();
        Deque<Integer> todo = new ArrayDeque<>();
        todo.push(run.finalStep().id());
        while (!todo.isEmpty()) {
            int id = todo.pop();
            if (seen.add(id)) {
                run.steps().get(id).inputs().forEach(todo::push);
            }
        }
        return seen;
    }
}
