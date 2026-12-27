import argparse
import csv
import os
import sys


DOMAINS = ("blocksworld", "depots", "gripper", "logistics")
NUMERIC_COLUMNS = ("sat_runtime", "hsp_runtime", "sat_makespan", "hsp_makespan")


def load_results(path, domains):
    with open(path, newline="", encoding="utf-8") as stream:
        reader = csv.DictReader(stream)
        required_columns = {"domain", "problem", *NUMERIC_COLUMNS}
        if not required_columns.issubset(reader.fieldnames or []):
            raise ValueError("Le CSV ne contient pas les colonnes de résultats attendues.")

        rows = []
        for row in reader:
            if row["domain"] not in domains:
                continue
            for column in NUMERIC_COLUMNS:
                value = row[column].strip()
                row[column] = float(value.replace(",", ".")) if value else None
            rows.append(row)
    return rows


def plot_results(rows, domains, output):
    try:
        import matplotlib.pyplot as plt
    except ImportError as error:
        raise RuntimeError(
            "Matplotlib est nécessaire. Installe-le avec "
            "`sudo apt install python3-matplotlib` dans WSL."
        ) from error

    os.makedirs(output, exist_ok=True)
    for domain in domains:
        domain_rows = [row for row in rows if row["domain"] == domain]
        domain_rows.sort(key=lambda row: row["hsp_runtime"])
        if not domain_rows:
            continue

        problems = [row["problem"] for row in domain_rows]
        x_values = range(len(problems))

        for metric, sat_key, hsp_key, ylabel in (
            ("runtime", "sat_runtime", "hsp_runtime", "Temps (secondes)"),
            ("makespan", "sat_makespan", "hsp_makespan", "Longueur du plan"),
        ):
            figure, axis = plt.subplots(figsize=(10, 6))
            axis.plot(x_values, [row[hsp_key] for row in domain_rows],
                      marker="o", label="HSP")
            axis.plot(x_values, [row[sat_key] for row in domain_rows],
                      marker="o", label="SAT")
            axis.set_xticks(list(x_values))
            axis.set_xticklabels(problems, rotation=45, ha="right")
            axis.set_xlabel("Problèmes (triés par temps HSP croissant)")
            axis.set_ylabel(ylabel)
            axis.set_title(domain + " - " + metric)
            axis.grid(True, alpha=0.3)
            axis.legend()
            figure.tight_layout()
            figure.savefig(os.path.join(output, domain + "_" + metric + ".png"),
                           dpi=150)
            plt.close(figure)
            print("Graphique créé :", os.path.join(output, domain + "_" + metric + ".png"))


def main():
    parser = argparse.ArgumentParser(
        description="Crée les graphiques depuis les résultats CSV sans relancer les planificateurs."
    )
    parser.add_argument("--input", default="results/all_results.csv",
                        help="CSV à lire (défaut : results/all_results.csv).")
    parser.add_argument("--output", default="results",
                        help="Dossier où enregistrer les graphiques.")
    parser.add_argument("--domains", nargs="+", choices=DOMAINS, default=DOMAINS,
                        help="Domaines à tracer (défaut : les quatre).")
    args = parser.parse_args()

    if not os.path.isfile(args.input):
        parser.error("Fichier de résultats introuvable : " + args.input)

    try:
        rows = load_results(args.input, args.domains)
        if not rows:
            parser.error("Aucun résultat trouvé pour les domaines sélectionnés.")
        plot_results(rows, args.domains, args.output)
    except (OSError, ValueError, RuntimeError) as error:
        print("Erreur :", error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
