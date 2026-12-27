# Planificateur PDDL avec SAT

Ce projet transforme un problème PDDL en formule SAT, la résout avec SAT4J,
puis reconstruit un plan. PDDL4J fournit l’analyse et l’instanciation PDDL.
VAL sert à vérifier les plans.

## Prérequis

Les commandes s’exécutent dans WSL, à la racine du projet. Java JDK et Python 3
doivent être disponibles. PDDL4J et SAT4J sont inclus dans `lib/`. Matplotlib
est nécessaire à la création des graphiques.

## Compilation

```wsl
javac -d classes -cp "lib/*" src/fr/uga/pddl4j/examples/sat/*.java
```

## Lancer le planificateur

Exemple avec le premier problème de Gripper :

```wsl
java -cp "classes:lib/*" fr.uga.pddl4j.examples.sat.SAT benchmarks/gripper/domain.pddl benchmarks/gripper/p01.pddl -i
```

Options principales : `-i` affiche les informations du problème, `-t <secondes>`
définit le timeout (600 secondes par défaut), `-V <chemin>` choisit l’exécutable
VAL et `--no-validation` désactive la validation.

## Comparer SAT et HSP

Le script teste les 10 premiers problèmes de `blocksworld`, `depots`, `gripper`
et `logistics`, avec un timeout de 300 secondes par planificateur. Cette limite
permet de maîtriser le temps de calcul, car certaines instances sont longues à
résoudre :

```wsl
python3 benchmark_compare.py
```

Pour choisir les domaines, le timeout, le nombre de problèmes ou le dossier de
résultats :

```wsl
python3 benchmark_compare.py --timeout 300 --domains blocksworld depots gripper logistics --max-problems 10 --output results
```

## Résultats

Le script enregistre les temps, les longueurs de plan et les statuts dans un
CSV par domaine et dans `results/all_results.csv`. Il crée aussi deux graphiques
PNG par domaine : runtime et longueur de plan. Les problèmes des graphiques
sont classés selon le runtime de HSP, du plus rapide au plus lent.

## Limites

Le planificateur n’accepte que les actions à effets inconditionnels et exécute
au plus une action par étape. L’encodage SAT peut être coûteux sur les grandes
instances.
