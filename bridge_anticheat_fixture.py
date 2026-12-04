#!/usr/bin/env python3
"""File-only replay contract for a server-side block-placement detector."""
import argparse
import json
import sys
from pathlib import Path

SCHEMA = "star.bridge-fixture.v1"
SCENARIOS = {
    "manual_line": ("allow", "Normal sequential placement", (0, 1, 2, 3), (0, 1, 2, 3)),
    "manual_pause": ("allow", "Normal placement with a pause", (0, 1, 2, 3), (0, 1, 4, 5)),
    "detached_line": ("flag", "Synthetic placements far from the recorded actor", (12, 13, 14, 15), (0, 1, 2, 3)),
}


def cases():
    for case, (expected, description, blocks, steps) in SCENARIOS.items():
        events = [
            {
                "type": "placement_sample",
                "step": step,
                "actor_position": [float(i), 65.0, 0.5],
                "block_position": [x, 64, 0],
            }
            for i, (x, step) in enumerate(zip(blocks, steps))
        ]
        yield {"schema": SCHEMA, "case": case, "description": description, "events": events}, expected


def emit(path, expected=False):
    with Path(path).open("x", encoding="utf-8", newline="\n") as stream:
        for data, decision in cases():
            row = {"case": data["case"], "decision": decision} if expected else data
            print(json.dumps(row, ensure_ascii=False, separators=(",", ":")), file=stream)


def read_decisions(path):
    results = {}
    with Path(path).open(encoding="utf-8-sig") as stream:
        for number, line in enumerate(stream, 1):
            if not line.strip():
                continue
            try:
                row = json.loads(line)
            except ValueError as error:
                raise ValueError(f"line {number}: invalid JSON: {error}") from error
            if not isinstance(row, dict):
                raise ValueError(f"line {number}: expected an object")
            case, decision = row.get("case"), row.get("decision")
            if not isinstance(case, str) or not case:
                raise ValueError(f"line {number}: missing or invalid case")
            if case in results:
                raise ValueError(f"line {number}: duplicate case {case}")
            if decision not in ("allow", "flag"):
                raise ValueError(f"line {number}: expected decision allow or flag")
            results[case] = decision
    return results


def check(path):
    actual = read_decisions(path)
    expected = {data["case"]: decision for data, decision in cases()}
    errors = 0
    for case, want in expected.items():
        got = actual.get(case)
        ok = want == got
        errors += not ok
        print(f"{'PASS' if ok else 'FAIL'} {case}: expected={want} actual={got or 'missing'}")
    for case in sorted(actual.keys() - expected.keys()):
        errors += 1
        print(f"FAIL {case}: unknown case")
    print(f"{len(expected)} expected cases, {errors} errors")
    return int(errors > 0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("generate", "expected", "check"):
        commands.add_parser(name).add_argument("path", type=Path)
    args = parser.parse_args()
    try:
        if args.command == "check":
            return check(args.path)
        emit(args.path, expected=args.command == "expected")
        return 0
    except (OSError, ValueError) as error:
        print(f"fixture: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
