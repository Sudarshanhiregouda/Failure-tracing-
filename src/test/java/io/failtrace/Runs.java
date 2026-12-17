package io.failtrace;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.failtrace.trace.Run;

/** Builds small runs for tests from compact JSON. */
public final class Runs {
    private static final ObjectMapper JSON = new ObjectMapper();

    private Runs() {
    }

    public static Run parse(String json) {
        try {
            Run run = JSON.readValue(json.replace('\'', '"'), Run.class);
            run.validate();
            return run;
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /**
     * Pune population density. The Researcher reports both lookups, the Analyst divides, the Writer answers.
     * Placeholders: %1$s population reported, %2$s density computed, %3$s answer, %4$s lookup city.
     */
    public static String densityRun(String reported, String computed, String answer, String lookupCity) {
        return String.format("""
                {'runId':'t1','steps':[
                 {'id':0,'agent':'User','kind':'input','inputs':[],'output':{'city':'Pune'}},
                 {'id':1,'agent':'Planner','kind':'plan','inputs':[0],'output':{'city':'Pune','metric':'density'}},
                 {'id':2,'agent':'Researcher','kind':'tool','name':'lookup','inputs':[1],'output':{'value':7400000},
                  'args':{'city':'%4$s','attribute':'population'}},
                 {'id':3,'agent':'Researcher','kind':'message','inputs':[2],'output':{'value':%1$s}},
                 {'id':4,'agent':'Researcher','kind':'tool','name':'lookup','inputs':[1],'output':{'value':516},
                  'args':{'city':'Pune','attribute':'area_km2'}},
                 {'id':5,'agent':'Researcher','kind':'message','inputs':[4],'output':{'value':516}},
                 {'id':6,'agent':'Analyst','kind':'compute','name':'div','inputs':[3,5],'output':{'value':%2$s}},
                 {'id':7,'agent':'Writer','kind':'answer','inputs':[6],'output':{'value':%3$s}}]}""",
                reported, computed, answer, lookupCity);
    }
}
