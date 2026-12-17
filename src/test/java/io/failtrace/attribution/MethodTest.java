package io.failtrace.attribution;

import io.failtrace.Runs;
import io.failtrace.trace.Run;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MethodTest {
    /** A wrong but unused lookup report (step 3) before the real mistake, an arithmetic slip (step 7). */
    private static final Run NOISY = Runs.parse("""
            {'runId':'n','steps':[
             {'id':0,'agent':'User','kind':'input','inputs':[],'output':{'city':'Pune'}},
             {'id':1,'agent':'Planner','kind':'plan','inputs':[0],'output':{'city':'Pune'}},
             {'id':2,'agent':'Researcher','kind':'tool','name':'lookup','inputs':[1],'output':{'value':33},
              'args':{'city':'Pune'}},
             {'id':3,'agent':'Researcher','kind':'message','inputs':[2],'output':{'value':330}},
             {'id':4,'agent':'Researcher','kind':'tool','name':'lookup','inputs':[1],'output':{'value':10},
              'args':{'city':'Pune'}},
             {'id':5,'agent':'Researcher','kind':'tool','name':'lookup','inputs':[1],'output':{'value':4},
              'args':{'city':'Pune'}},
             {'id':6,'agent':'Researcher','kind':'message','inputs':[4],'output':{'value':10}},
             {'id':7,'agent':'Analyst','kind':'compute','name':'div','inputs':[6,5],'output':{'value':25}},
             {'id':8,'agent':'Writer','kind':'answer','inputs':[7],'output':{'value':25}}]}""");

    @Test
    void lineageIgnoresMistakesThatNeverReachTheAnswer() {
        assertThat(Method.FIRST_FLAG.attribute(NOISY).step()).isEqualTo(3);
        Attribution a = Method.LINEAGE.attribute(NOISY);
        assertThat(a.step()).isEqualTo(7);
        assertThat(a.agent()).isEqualTo("Analyst");
        assertThat(a.reason()).startsWith("recompute");
    }

    @Test
    void withNoFailedCheckOnThePathLineageBlamesTheEarliestDecision() {
        Run clean = Runs.parse(Runs.densityRun("7400000", "14341.09", "14341.09", "Pune"));
        Attribution a = Method.LINEAGE.attribute(clean);
        assertThat(a.step()).isEqualTo(1);
        assertThat(a.agent()).isEqualTo("Planner");
    }

    @Test
    void baselines() {
        assertThat(Method.LAST_STEP.attribute(NOISY).step()).isEqualTo(8);
        assertThat(Method.FIRST_STEP.attribute(NOISY).step()).isEqualTo(1);
        assertThat(Method.RANDOM.attribute(NOISY).step()).isEqualTo(Method.RANDOM.attribute(NOISY).step()).isPositive();
    }
}
