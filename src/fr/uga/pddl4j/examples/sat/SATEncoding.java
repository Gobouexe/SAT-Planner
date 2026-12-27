package fr.uga.pddl4j.examples.sat;

import fr.uga.pddl4j.plan.Plan;
import fr.uga.pddl4j.plan.SequentialPlan;
import fr.uga.pddl4j.problem.InitialState;
import fr.uga.pddl4j.problem.Problem;
import fr.uga.pddl4j.problem.operator.Action;
import fr.uga.pddl4j.problem.operator.Condition;
import fr.uga.pddl4j.problem.operator.Effect;
import org.sat4j.core.Vec;
import org.sat4j.core.VecInt;
import org.sat4j.specs.IVecInt;

import java.util.ArrayList;
import java.util.List;

/**
 * Encoding of a planning problem into a SAT formula (CNF), and decoding of a
 * model of this formula into a plan.
 *
 * <p>
 * The formula for a plan of maximum size n must be satisfiable if and only if
 * there is a plan of at most n steps. Each fluent at each time step and each
 * action at each time step must be represented by a SAT variable.
 * </p>
 *
 * <p>
 * SAT4J reminders:
 * </p>
 * <ul>
 * <li>a variable is a strictly positive integer (1, 2, 3, ...): 0 is not a
 * valid variable;</li>
 * <li>a literal is a variable x (x is true) or its opposite -x (x is false);</li>
 * <li>a clause is an IVecInt: new VecInt(new int[] {x, -y, z}) means
 * (x OR NOT y OR z);</li>
 * <li>add a clause to the formula with: clauses.push(new VecInt(new int[] {...}));</li>
 * <li>a model returned by the solver is an int[] containing, for each variable
 * v, v if v is true and -v if v is false.</li>
 * </ul>
 *
 * <p>
 * See {@link Helpers} to know how to access the fluents, the actions, the
 * initial state and the goal of the problem.
 * </p>
 *
 */
public class SATEncoding {

    /**
     * The problem to encode.
     */
    private final Problem problem;

    /**
     * Creates the encoding of a problem.
     *
     * @param problem the problem to encode.
     */
    public SATEncoding(Problem problem) {
        this.problem = problem;
    }

    private int getFluentVariable(int fluentIndex, int time) {
        return time * problem.getFluents().size() + fluentIndex + 1;
    }

    private int getActionVariable(int actionIndex, int time, int sizePlan) {
        final int firstActionVariable =
            (sizePlan + 1) * problem.getFluents().size() + 1;
        return firstActionVariable
            + time * problem.getActions().size()
            + actionIndex;
    }

    // ==================================================================================
    // VARIABLES OF THE FORMULA
    // ==================================================================================

    /**
     * Returns the number of variables of the formula for a plan of maximum size
     * sizePlan (used to initialize the SAT solver).
     *
     * @param sizePlan the maximum size of the plan.
     * @return the number of variables.
     */
    public int getNumberOfVariables(int sizePlan) {
        final int fluentVariables = (sizePlan + 1) * problem.getFluents().size();
        final int actionVariables = sizePlan * problem.getActions().size();
        return fluentVariables + actionVariables;
    }

    // ==================================================================================
    // ENCODING
    // ==================================================================================

    /**
     * Encodes the initial state.
     *
     * @param clauses the formula to which the clauses are added.
     */
    private void encodeInitialState(Vec<IVecInt> clauses) {
        final InitialState initialState = problem.getInitialState();

        for (int fluent : Helpers.getFluentIndices(initialState.getPositiveFluents())) {
            clauses.push(new VecInt(new int[]{getFluentVariable(fluent, 0)}));
        }
        for (int fluent : Helpers.getFluentIndices(
                Helpers.getNegativeFluentsOfInitialState(problem))) {
            clauses.push(new VecInt(new int[]{-getFluentVariable(fluent, 0)}));
        }
    }

    /**
     * Encodes the goal.
     *
     * @param sizePlan the maximum size of the plan.
     * @param clauses  the formula to which the clauses are added.
     */
    private void encodeGoal(int sizePlan, Vec<IVecInt> clauses) {
        final Condition goal = problem.getGoal();

        for (int fluent : Helpers.getFluentIndices(goal.getPositiveFluents())) {
            clauses.push(new VecInt(new int[]{getFluentVariable(fluent, sizePlan)}));
        }
        for (int fluent : Helpers.getFluentIndices(goal.getNegativeFluents())) {
            clauses.push(new VecInt(new int[]{-getFluentVariable(fluent, sizePlan)}));
        }
    }

    /**
     * Encodes the actions: their preconditions and their effects.
     *
     * @param sizePlan the maximum size of the plan.
     * @param clauses  the formula to which the clauses are added.
     */
    private void encodeActions(int sizePlan, Vec<IVecInt> clauses) {
        final int actionCount = problem.getActions().size();

        for (int time = 0; time < sizePlan; time++) {
            for (int actionIndex = 0; actionIndex < actionCount; actionIndex++) {
                final Action action = problem.getActions().get(actionIndex);
                final int actionVariable = getActionVariable(actionIndex, time, sizePlan);
                final Condition precondition = action.getPrecondition();

                for (int fluent : Helpers.getFluentIndices(precondition.getPositiveFluents())) {
                    clauses.push(new VecInt(new int[]{
                        -actionVariable,
                        getFluentVariable(fluent, time)
                    }));
                }
                for (int fluent : Helpers.getFluentIndices(precondition.getNegativeFluents())) {
                    clauses.push(new VecInt(new int[]{
                        -actionVariable,
                        -getFluentVariable(fluent, time)
                    }));
                }

                final Effect effect = action.getUnconditionalEffect();
                for (int fluent : Helpers.getFluentIndices(effect.getPositiveFluents())) {
                    clauses.push(new VecInt(new int[]{
                        -actionVariable,
                        getFluentVariable(fluent, time + 1)
                    }));
                }
                for (int fluent : Helpers.getFluentIndices(effect.getNegativeFluents())) {
                    clauses.push(new VecInt(new int[]{
                        -actionVariable,
                        -getFluentVariable(fluent, time + 1)
                    }));
                }
            }
        }
    }

    /**
     * Encodes the explanatory frame axioms: if a fluent changes its value between
     * two consecutive time steps, an action that can cause this change was
     * executed.
     *
     * @param sizePlan the maximum size of the plan.
     * @param clauses  the formula to which the clauses are added.
     */
    private void encodeFrameAxioms(int sizePlan, Vec<IVecInt> clauses) {
        final int fluentCount = problem.getFluents().size();

        for (int fluent = 0; fluent < fluentCount; fluent++) {
            final List<Integer> adders = new ArrayList<>();
            final List<Integer> deleters = new ArrayList<>();

            for (int actionIndex = 0; actionIndex < problem.getActions().size(); actionIndex++) {
                final Effect effect = problem.getActions().get(actionIndex)
                    .getUnconditionalEffect();
                if (effect.getPositiveFluents().get(fluent)) {
                    adders.add(actionIndex);
                }
                if (effect.getNegativeFluents().get(fluent)) {
                    deleters.add(actionIndex);
                }
            }

            for (int time = 0; time < sizePlan; time++) {
                final int current = getFluentVariable(fluent, time);
                final int next = getFluentVariable(fluent, time + 1);

                int[] falseToTrue = new int[2 + adders.size()];
                falseToTrue[0] = current;
                falseToTrue[1] = -next;
                for (int i = 0; i < adders.size(); i++) {
                    falseToTrue[i + 2] = getActionVariable(adders.get(i), time, sizePlan);
                }
                clauses.push(new VecInt(falseToTrue));

                int[] trueToFalse = new int[2 + deleters.size()];
                trueToFalse[0] = -current;
                trueToFalse[1] = next;
                for (int i = 0; i < deleters.size(); i++) {
                    trueToFalse[i + 2] = getActionVariable(deleters.get(i), time, sizePlan);
                }
                clauses.push(new VecInt(trueToFalse));
            }
        }
    }

    /**
     * Encodes the mutual exclusion of the actions: at most one action is executed
     * at each time step.
     *
     * @param sizePlan the maximum size of the plan.
     * @param clauses  the formula to which the clauses are added.
     */
    private void encodeActionMutex(int sizePlan, Vec<IVecInt> clauses) {
        final int actionCount = problem.getActions().size();

        for (int time = 0; time < sizePlan; time++) {
            for (int left = 0; left < actionCount; left++) {
                for (int right = left + 1; right < actionCount; right++) {
                    clauses.push(new VecInt(new int[]{
                        -getActionVariable(left, time, sizePlan),
                        -getActionVariable(right, time, sizePlan)
                    }));
                }
            }
        }
    }

    /**
     * Encodes the problem into a CNF formula that is satisfiable if and only if
     * there is a plan of at most sizePlan steps.
     *
     * @param sizePlan the maximum size of the plan.
     * @return the clauses of the formula.
     */
    public Vec<IVecInt> encode(int sizePlan) {
        Vec<IVecInt> clauses = new Vec<>();
        encodeInitialState(clauses);
        encodeGoal(sizePlan, clauses);
        encodeActions(sizePlan, clauses);
        encodeFrameAxioms(sizePlan, clauses);
        encodeActionMutex(sizePlan, clauses);
        return clauses;
    }

    // ==================================================================================
    // DECODING
    // ==================================================================================

    /**
     * Builds the plan from a model of the formula.
      * Use plan.add(plan.size(), action) to add an action at the end of the plan
     * (the actions must be added in the order of the time steps).
     *
     * @param model    the model returned by the SAT solver.
     * @param sizePlan the maximum size of the plan.
     * @return the plan.
     */
    public Plan decode(int[] model, int sizePlan) {
        Plan plan = new SequentialPlan();
        for (int time = 0; time < sizePlan; time++) {
            for (int actionIndex = 0; actionIndex < problem.getActions().size(); actionIndex++) {
                final int actionVariable =
                    getActionVariable(actionIndex, time, sizePlan);
                if (model[actionVariable - 1] > 0) {
                    final Action action = problem.getActions().get(actionIndex);
                    plan.add(plan.size(), action);
                }
            }
        }
        return plan;
    }
}
