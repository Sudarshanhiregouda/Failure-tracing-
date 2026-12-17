# failure-tracing

Which agent broke this multi-agent run, and at which step? A Spring Boot service that takes a run as a list of steps, records which step's output fed which later step, runs cheap checks on every hand-off, and names the step to blame.

## The problem

When a multi-agent system gives a wrong answer, someone has to read the whole log to find out who caused it. Research says automatic blame is still unsolved:

- **Who&When** (Zhang et al., ICML 2025, arXiv 2505.00212): on 184 failed runs, the best method names the right agent 53.5% of the time and the right step 14.2% of the time.
- **Structural Baselines** (arXiv 2610.16661): simple position rules such as "blame the last step" are hard to beat, and on the agent splits no method they tested beat them.

The gap both papers point to: methods read the log as text and ignore its structure, meaning which output actually flowed into which input. This project uses that structure.

## How it works

1. **Ingest.** `POST /api/runs` takes a run: each step has an id, the agent, a kind (`input`, `plan`, `tool`, `message`, `compute`, `answer`), the step ids it read from (`inputs`), its output, and tool arguments. This maps one to one onto OpenTelemetry spans with span links.
2. **Lineage.** Walk the inputs back from the final answer. Steps off that path, such as a wrong lookup nobody used or a calculation that was redone, cannot have caused the wrong answer.
3. **Checks on each hand-off.**
   - `relay`: a message passes on a number different from the one its input produced.
   - `arguments`: a tool was called with a city or attribute the plan did not decide.
   - `recompute`: a known formula (division, growth %, per million, percent) gives a different result from the one reported.
4. **Blame.** `GET /api/runs/{id}/attribution?method=lineage` returns the earliest flagged step on the lineage. With no flag on the lineage, it blames the earliest plan step on the path, since a wrong plan passes every check.

Other methods for comparison: `last_step`, `first_step`, `random`, `first_flag` (earliest flagged step anywhere).

```bash
curl -X POST localhost:8080/api/runs -H "X-API-Key: $KEY" -H 'Content-Type: application/json' -d @run.json
curl -H "X-API-Key: $KEY" 'localhost:8080/api/runs/r-001/attribution?method=lineage'
# {"method":"lineage","step":6,"agent":"Analyst","reason":"recompute: div of [7400000, 516] is 14341.09, step says 1434.11","flags":[...],"lineage":[0,1,2,3,4,5,6,7]}
```

## Results

Data set: 1,000 failed runs from `datasets/injected/build_runs.py` (seed 5). A User asks a metric about a city, a Planner picks it, a Researcher looks up facts (with timeouts and retries), an Analyst computes, a Writer answers. One fault is injected per run and the faulty step is the label. Faults: wrong tool argument 195, arithmetic error 182, wrong plan 171, dropped or changed number in a hand-off 163, misreported tool result 161, stale tool data 128. Noise in some runs: a wrong but unused lookup report, a wrong calculation that was redone. Runs are 8 to 14 steps, and the faulty step is the last step in 16% of them.

| Method | Agent (all) | Step (all) | Step, checkable faults | Step, hidden faults | Step, runs with noise |
|---|---|---|---|---|---|
| last_step | 16.3% | 16.3% | 23.2% | 0.0% | 17.6% |
| first_step | 17.1% | 17.1% | 0.0% | 57.2% | 16.4% |
| random | 37.0% | 10.7% | 11.3% | 9.4% | 10.0% |
| first_flag | 62.1% | 53.3% | 76.0% | 0.0% | 40.9% |
| **lineage** | **87.2%** | **87.2%** | **100%** | **57.2%** | **86.1%** |

Full numbers: `results/injected-2026-12-17.json`. Reproduce:

```bash
mvn -B -q package -DskipTests
java -jar target/failtrace-*.jar --spring.profiles.active=eval
```

### What these numbers do and do not show

- **100% on checkable faults is by construction.** The checks look for exactly the kinds of mistakes the generator injects. The real result is the difference between `first_flag` and `lineage`: same checks, but following the data path removes the noise, 76% to 100% on checkable faults and 40.9% to 86.1% on runs with noise.
- **Hidden faults are the open part.** A wrong plan or stale tool data passes every check. The fallback (blame the earliest plan step) gets wrong plans right and stale data wrong, which is the 57.2%. Catching these needs a model judge or a replay against fresh data.
- **This is synthetic data, not Who&When.** The Who&When logs are on Hugging Face, which this build environment could not reach, and they record conversations rather than which output fed which input. Running on them needs a step that recovers those links from the text. Until then, compare these numbers to the papers only as a direction, not head to head.

## Run it

```bash
export APP_API_KEYS="demo:$(openssl rand -hex 24)"   # tenant:key pairs, comma separated
docker compose up --build        # service on :8080
mvn -B verify                    # 25 tests: checks, lineage, methods, eval, API, auth, limits
python3 datasets/injected/build_runs.py   # regenerate the data set
```

Stack: Java 17+, Spring Boot 3.3, Jackson, JUnit 5, MockMvc. Runs are kept in memory (last 10,000).

## Security and errors

- **API keys.** Every call except `/actuator/health` and `/actuator/info` needs an `X-API-Key` header. Keys come from `APP_API_KEYS` as `tenant:key` pairs; the service refuses to start without one, and keys shorter than 16 characters are rejected. Only SHA-256 hashes are held in memory and comparison is constant time.
- **Tenants.** Each key is a tenant. A run sent with one key is invisible to every other key, and a run id cannot be overwritten (a repeat gets 409).
- **Size limits.** Bodies over `APP_MAX_REQUEST_SIZE` (default 2 MB) get 413, whether the length is declared or the body is chunked. Runs are capped at 10,000 steps.
- **Errors.** Every error is an RFC 9457 problem response (`application/problem+json`). Validation errors list every bad field. Unexpected errors are logged with an id and answered with a generic 500, so no stack trace or class name reaches the caller.

## Roadmap

1. OTLP ingest, so real agent frameworks that export OpenTelemetry traces can send runs directly.
2. Kafka ingestion and Postgres storage for runs and flags.
3. Replay: rerun one step with a fixed input and see whether the final answer becomes right (counterfactual blame).
4. Model judge for hidden faults (wrong plan, stale data). Uses a paid model API.
5. Evaluate on Who&When after recovering input links from the logs.

## References

- Zhang et al., Which Agent Causes Task Failures and When? (Who&When), ICML 2025, arXiv 2505.00212
- Structural Baselines for multi-agent failure attribution, arXiv 2610.16661
- OpenTelemetry trace spec, span links
