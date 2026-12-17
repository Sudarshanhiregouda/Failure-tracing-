"""Generates failed multi-agent runs with one known decisive mistake each.

Four agents answer a numeric question: a Planner picks the city and metric, a Researcher calls a
lookup tool and reports what it got, an Analyst computes the metric, a Writer gives the answer.
Every step records which earlier steps it used (its inputs), like span links in a trace.

Each run gets one decisive fault, the earliest mistake that makes the final answer wrong, and may
also carry noise: mistakes that do not reach the answer (an unused lookup misreported, a wrong
calculation the Analyst then redoes) and extra steps (tool retries, re-checks) that move the fault
around in the log.

Some faults leave a visible inconsistency in the trace (a reported number differs from what the tool
returned); two do not (a wrong plan, a tool returning stale data). The labels say which is which,
so results can be broken down by fault type.

Usage: python3 build_runs.py  -> writes runs.json next to this file.
"""
import json
import random
from pathlib import Path

SEED = 5
N_RUNS = 1000

CITIES = {
    "Pune": {"population": 7_400_000, "area_km2": 516, "population_2015": 6_200_000, "metro_km": 33,
             "rail_km": 120},
    "Lyon": {"population": 520_000, "area_km2": 48, "population_2015": 506_000, "metro_km": 32, "rail_km": 85},
    "Osaka": {"population": 2_750_000, "area_km2": 225, "population_2015": 2_690_000, "metro_km": 137,
              "rail_km": 410},
    "Denver": {"population": 716_000, "area_km2": 401, "population_2015": 682_000, "metro_km": 0,
               "rail_km": 95},
    "Leeds": {"population": 812_000, "area_km2": 552, "population_2015": 784_000, "metro_km": 0, "rail_km": 70},
    "Porto": {"population": 232_000, "area_km2": 41, "population_2015": 215_000, "metro_km": 70, "rail_km": 60},
    "Kochi": {"population": 2_100_000, "area_km2": 285, "population_2015": 1_900_000, "metro_km": 28,
              "rail_km": 50},
    "Seville": {"population": 684_000, "area_km2": 141, "population_2015": 690_000, "metro_km": 18,
                "rail_km": 40},
}

# metric -> (formula, attribute a, attribute b)
METRICS = {
    "population density": ("div", "population", "area_km2"),
    "population growth since 2015 (%)": ("growth_pct", "population_2015", "population"),
    "metro km per million people": ("per_million", "metro_km", "population"),
    "share of rail network that is metro (%)": ("pct", "metro_km", "rail_km"),
}

VISIBLE = ["misreported_tool_result", "wrong_tool_argument", "arithmetic_error", "dropped_in_handoff"]
HIDDEN = ["wrong_plan", "stale_tool_data"]


def compute(formula, a, b):
    if formula == "div":
        return round(a / b, 2)
    if formula == "growth_pct":
        return round((b - a) / a * 100, 2)
    if formula == "per_million":
        return round(a / (b / 1_000_000), 2)
    if formula == "pct":
        return round(a / b * 100, 2)
    raise ValueError(formula)


def wrong_number(rng, x):
    """A plausible mistake: a slip of digits, a factor of ten, or a small drift."""
    choice = rng.choice(["scale", "drift", "digits"])
    if choice == "scale":
        y = x * rng.choice([10, 0.1])
    elif choice == "drift":
        y = x * rng.uniform(0.7, 0.9) if rng.random() < 0.5 else x * rng.uniform(1.1, 1.3)
    else:
        s = str(int(x)) if float(x).is_integer() else f"{x:.2f}"
        digits = [i for i, c in enumerate(s) if c.isdigit()]
        if len(digits) >= 2:
            i, j = rng.sample(digits, 2)
            chars = list(s)
            chars[i], chars[j] = chars[j], chars[i]
            y = float("".join(chars))
        else:
            y = x + 1
        if y == x:
            y = x + 1
    if isinstance(x, int) or float(x).is_integer():
        y = int(round(y))
        if y == x:
            y = x + 1
    else:
        y = round(y, 2)
        if y == x:
            y = round(x + 0.01, 2)
    return y


class Run:
    def __init__(self):
        self.steps = []

    def add(self, agent, kind, name, inputs, output, args=None, note=None):
        step = {"id": len(self.steps), "agent": agent, "kind": kind, "name": name,
                "inputs": inputs, "output": output}
        if args is not None:
            step["args"] = args
        if note:
            step["note"] = note
        self.steps.append(step)
        return step["id"]


def build_run(rng, run_id):
    city = rng.choice(list(CITIES))
    metric = rng.choice(list(METRICS))
    fault = rng.choice(VISIBLE + HIDDEN)
    noise = rng.random() < 0.5
    r = Run()
    decisive = None

    task = f"What is the {metric} of {city}?"
    t = r.add("User", "input", "task", [], {"city": city, "metric": metric}, note=task)

    plan_city, plan_metric = city, metric
    if fault == "wrong_plan":
        plan_metric = rng.choice([m for m in METRICS if m != metric])
    p = r.add("Planner", "plan", "plan", [t], {"city": plan_city, "metric": plan_metric})
    if fault == "wrong_plan":
        decisive = p
    formula, attr_a, attr_b = METRICS[plan_metric]

    def lookup(attr):
        nonlocal decisive
        arg_city = plan_city
        if fault == "wrong_tool_argument" and attr == attr_a and decisive is None:
            arg_city = rng.choice([c for c in CITIES if c != plan_city])
        # an occasional failed call and retry moves later steps around
        if rng.random() < 0.25:
            r.add("Researcher", "tool", "lookup", [p], {"error": "timeout"},
                  args={"city": arg_city, "attribute": attr})
        value = CITIES[arg_city][attr]
        call = r.add("Researcher", "tool", "lookup", [p], {"value": value},
                     args={"city": arg_city, "attribute": attr})
        if arg_city != plan_city:
            decisive = call
        if fault == "stale_tool_data" and attr == attr_b and decisive is None:
            r.steps[call]["output"] = {"value": wrong_number(rng, value)}
            decisive = call
        reported = r.steps[call]["output"]["value"]
        if fault == "misreported_tool_result" and attr == attr_a and decisive is None:
            reported = wrong_number(rng, reported)
            msg = r.add("Researcher", "message", "report", [call], {"attribute": attr, "value": reported})
            decisive = msg
            return msg
        return r.add("Researcher", "message", "report", [call], {"attribute": attr, "value": reported})

    a = lookup(attr_a)
    if noise and rng.random() < 0.5:
        # an unused lookup, misreported: a mistake that never reaches the answer
        extra = rng.choice([x for x in CITIES[plan_city] if x not in (attr_a, attr_b)])
        call = r.add("Researcher", "tool", "lookup", [p], {"value": CITIES[plan_city][extra]},
                     args={"city": plan_city, "attribute": extra})
        r.add("Researcher", "message", "report", [call],
              {"attribute": extra, "value": wrong_number(rng, CITIES[plan_city][extra])})
    b = lookup(attr_b)

    va, vb = r.steps[a]["output"]["value"], r.steps[b]["output"]["value"]
    correct_result = compute(formula, va, vb)
    if noise and fault != "arithmetic_error" and rng.random() < 0.5:
        # a wrong first attempt that the Analyst catches and redoes
        r.add("Analyst", "compute", formula, [a, b], {"value": wrong_number(rng, correct_result)})
        r.add("Analyst", "message", "recheck", [a], {"note": "re-checking inputs"})
    result = correct_result
    if fault == "arithmetic_error" and decisive is None:
        result = wrong_number(rng, correct_result)
    c = r.add("Analyst", "compute", formula, [a, b], {"value": result})
    if fault == "arithmetic_error" and decisive is None:
        decisive = c

    final_value = result
    if fault == "dropped_in_handoff" and decisive is None:
        final_value = wrong_number(rng, result)
    w = r.add("Writer", "answer", "final_answer", [c], {"value": final_value})
    if fault == "dropped_in_handoff" and decisive is None:
        decisive = w

    truth_formula, ta, tb = METRICS[metric]
    expected = compute(truth_formula, CITIES[city][ta], CITIES[city][tb])
    assert decisive is not None, fault
    return {
        "runId": f"run-{run_id:04d}",
        "task": task,
        "expected": expected,
        "steps": r.steps,
        "label": {"step": decisive, "agent": r.steps[decisive]["agent"], "fault": fault,
                  "visible": fault in VISIBLE, "noise": noise},
    }


def build():
    rng = random.Random(SEED)
    runs = []
    i = 0
    while len(runs) < N_RUNS:
        run = build_run(rng, i)
        i += 1
        final = run["steps"][-1]["output"]["value"]
        if final == run["expected"]:
            continue  # the mistake happened not to change the answer: not a failed run
        runs.append(run)
    return runs


if __name__ == "__main__":
    runs = build()
    out = Path(__file__).with_name("runs.json")
    out.write_text(json.dumps(runs, indent=1) + "\n")
    from collections import Counter
    print(len(runs), "runs;", Counter(r["label"]["fault"] for r in runs))
    print("steps per run:", min(len(r["steps"]) for r in runs), "to", max(len(r["steps"]) for r in runs))
    print("decisive step is the last step in", sum(r["label"]["step"] == len(r["steps"]) - 1 for r in runs), "runs")
