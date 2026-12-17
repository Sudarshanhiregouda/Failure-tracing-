package io.failtrace.trace;

import io.failtrace.Runs;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RunTest {
    @Test
    void lineageFollowsInputsBackFromTheAnswer() {
        Run run = Runs.parse(Runs.densityRun("7400000", "14341.09", "14341.09", "Pune"));
        assertThat(Lineage.of(run)).containsExactly(0, 1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void stepsOffThePathAreNotInTheLineage() {
        Run run = Runs.parse("""
                {'runId':'x','steps':[
                 {'id':0,'agent':'User','kind':'input','inputs':[],'output':{}},
                 {'id':1,'agent':'A','kind':'message','inputs':[0],'output':{'value':1}},
                 {'id':2,'agent':'B','kind':'message','inputs':[0],'output':{'value':2}},
                 {'id':3,'agent':'C','kind':'answer','inputs':[2],'output':{'value':2}},
                 {'id':4,'agent':'C','kind':'message','inputs':[3],'output':{'note':'done'}}]}""");
        assertThat(run.finalStep().id()).isEqualTo(3);
        assertThat(Lineage.of(run)).containsExactly(0, 2, 3);
    }

    @Test
    void rejectsInputsThatPointForwardOrIdsOutOfOrder() {
        assertThatThrownBy(() -> Runs.parse("""
                {'runId':'x','steps':[{'id':0,'agent':'A','kind':'message','inputs':[1],'output':{}},
                 {'id':1,'agent':'A','kind':'message','inputs':[],'output':{}}]}"""))
                .hasMessageContaining("not an earlier step");
        assertThatThrownBy(() -> Runs.parse("""
                {'runId':'x','steps':[{'id':3,'agent':'A','kind':'message','inputs':[],'output':{}}]}"""))
                .hasMessageContaining("has id 3");
    }
}
