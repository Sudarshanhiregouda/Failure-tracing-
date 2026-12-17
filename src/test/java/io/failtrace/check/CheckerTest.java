package io.failtrace.check;

import io.failtrace.Runs;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CheckerTest {
    @Test
    void cleanRunHasNoFlags() {
        // 7,400,000 / 516 = 14341.085..., reported rounded to two decimals
        assertThat(Checker.check(Runs.parse(Runs.densityRun("7400000", "14341.09", "14341.09", "Pune")))).isEmpty();
    }

    @Test
    void flagsANumberPassedOnWrongly() {
        assertThat(Checker.check(Runs.parse(Runs.densityRun("4700000", "9108.53", "9108.53", "Pune"))))
                .extracting(Flag::step, Flag::check).containsExactly(org.assertj.core.groups.Tuple.tuple(3, "relay"));
    }

    @Test
    void flagsAToolCalledWithArgumentsThePlanDidNotDecide() {
        assertThat(Checker.check(Runs.parse(Runs.densityRun("7400000", "14341.09", "14341.09", "Lyon"))))
                .extracting(Flag::step, Flag::check).containsExactly(org.assertj.core.groups.Tuple.tuple(2, "arguments"));
    }

    @Test
    void flagsArithmeticAndHandoffMistakes() {
        assertThat(Checker.check(Runs.parse(Runs.densityRun("7400000", "1434.11", "1434.11", "Pune"))))
                .extracting(Flag::step).containsExactly(6);
        assertThat(Checker.check(Runs.parse(Runs.densityRun("7400000", "14341.09", "14431.09", "Pune"))))
                .extracting(Flag::step).containsExactly(7);
    }

    @Test
    void unknownFunctionsAreNotJudged() {
        String json = Runs.densityRun("7400000", "1", "1", "Pune").replace("'name':'div'", "'name':'custom'");
        assertThat(Checker.check(Runs.parse(json))).isEmpty();
    }
}
