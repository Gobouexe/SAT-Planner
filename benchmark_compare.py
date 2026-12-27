import argparse
import csv
import glob
import os
import re
import subprocess
import sys
import time


DOMAINS = ("blocksworld", "depots", "gripper", "logistics")


def replace_decimal(text):
    return float(text.replace(",", "."))


def run_planner(command):
    started = time.monotonic()
    try:
        process = subprocess.run(
            command,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=arg.timeout,
        )
    except subprocess.TimeoutExpired:
        return arg.timeout, None, "timeout"

    output = process.stdout

    runtime_match = re.search(
        r"([0-9]+(?:[.,][0-9]+)?)\s+seconds\s+total time",
        output,
    )
    runtime = (
        replace_decimal(runtime_match.group(1))
        if runtime_match
        else time.monotonic() - started
    )

    plan_section_match = re.search(
        r"found plan as follows:\s*(.*?)\s*time spent:",
        output,
        re.IGNORECASE | re.DOTALL,
    )
    makespan = None
    if plan_section_match:
        makespan = len(re.findall(
            r"^\s*\d+\s*:?",
            plan_section_match.group(1),
            re.MULTILINE,
        ))

    if makespan is not None:
        status = "ok"
    elif re.search(r"\btimeout\b", output, re.IGNORECASE):
        status = "timeout"
    else:
        status = "no_plan"
    return runtime, makespan, status


def java_classpath():
    return "classes" + os.pathsep + "lib" + os.sep + "*"


def main():
    global arg
    parser = argparse.ArgumentParser(
        description="Compare the PDDL4J SAT and HSP planners.",
    )
    parser.add_argument("--timeout", type=int, default=300)
    parser.add_argument("--output", default="results")
    parser.add_argument(
        "--domains",
        nargs="+",
        choices=DOMAINS,
        default=DOMAINS,
        help="Domains to benchmark (default: all four).",
    )
    parser.add_argument(
        "--max-problems",
        type=int,
        default=10,
        help="Maximum number of problems to run per domain.",
    )
    arg = parser.parse_args()
    if arg.timeout < 1:
        parser.error("--timeout must be at least 1 second")
    if arg.max_problems is not None and arg.max_problems < 1:
        parser.error("--max-problems must be at least 1")

    os.makedirs(arg.output, exist_ok=True)
    rows = []

    for domain in arg.domains:
        domain_dir = os.path.join("benchmarks", domain)
        if not os.path.isdir(domain_dir):
            print("Missing domain directory:", domain_dir, file=sys.stderr)
            continue

        problem_files = sorted(glob.glob(os.path.join(domain_dir, "p*.pddl")))
        if arg.max_problems is not None:
            problem_files = problem_files[:arg.max_problems]
        domain_rows = []

        for problem in problem_files:
            base = os.path.splitext(os.path.basename(problem))[0]
            domain_arg = os.path.join(domain_dir, "domain.pddl")
            print("Running", domain, base)

            sat_runtime, sat_makespan, sat_status = run_planner([
                "java",
                "-cp",
                java_classpath(),
                "fr.uga.pddl4j.examples.sat.SAT",
                domain_arg,
                problem,
                "-t",
                str(arg.timeout),
            ])
            hsp_runtime, hsp_makespan, hsp_status = run_planner([
                "java",
                "-cp",
                java_classpath(),
                "fr.uga.pddl4j.planners.statespace.HSP",
                domain_arg,
                problem,
                "-t",
                str(arg.timeout),
            ])

            domain_rows.append({
                "domain": domain,
                "problem": base,
                "sat_runtime": sat_runtime,
                "hsp_runtime": hsp_runtime,
                "sat_makespan": sat_makespan,
                "hsp_makespan": hsp_makespan,
                "sat_status": sat_status,
                "hsp_status": hsp_status,
            })
            rows.append(domain_rows[-1])

            write_csv(os.path.join(arg.output, domain + ".csv"), domain_rows)
            write_csv(os.path.join(arg.output, "all_results.csv"), rows)

        domain_rows.sort(key=lambda row: row["hsp_runtime"])
        write_csv(os.path.join(arg.output, domain + ".csv"), domain_rows)

    write_csv(os.path.join(arg.output, "all_results.csv"), rows)

    try:
        import matplotlib.pyplot as plt
    except ImportError:
        print("matplotlib is not installed; CSV results were generated.")
        return

    for domain in arg.domains:
        domain_rows = [
            row for row in rows
            if row["domain"] == domain
        ]
        domain_rows.sort(key=lambda row: row["hsp_runtime"])
        if not domain_rows:
            continue

        problems = [row["problem"] for row in domain_rows]
        x = range(len(problems))

        for metric, sat_key, hsp_key, ylabel in (
            ("runtime", "sat_runtime", "hsp_runtime", "Total runtime (seconds)"),
            ("makespan", "sat_makespan", "hsp_makespan", "Plan length"),
        ):
            fig, ax = plt.subplots(figsize=(10, 6))
            ax.plot(x, [row[hsp_key] for row in domain_rows],
                    marker="o", label="HSP")
            ax.plot(x, [row[sat_key] for row in domain_rows],
                    marker="o", label="SAT")
            ax.set_xticks(list(x))
            ax.set_xticklabels(problems, rotation=45, ha="right")
            ax.set_xlabel("Problems (ordered by HSP runtime)")
            ax.set_ylabel(ylabel)
            ax.set_title(domain + " - " + metric)
            ax.grid(True, alpha=0.3)
            ax.legend()
            fig.tight_layout()
            fig.savefig(os.path.join(arg.output, domain + "_" + metric + ".png"),
                        dpi=150)
            plt.close(fig)


def write_csv(path, rows):
    if not rows:
        return
    with open(path, "w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)


if __name__ == "__main__":
    main()
