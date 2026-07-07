package com.cspsolver.problems;

import com.cspsolver.core.model.Assignment;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Variable;
import com.cspsolver.solver.SolverResult;
import com.cspsolver.solver.backtracking.BacktrackingSolver;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for solving graph coloring instances end to end through the
 * backtracking solver.
 */
class GraphColoringProblemTest {

    @Test
    void petersenGraphIsThreeColorable() {
        GraphColoringProblem problem = GraphColoringProblem.petersen();
        CSP<Integer> csp = problem.create();

        SolverResult<Integer> result = new BacktrackingSolver<Integer>().solve(csp);

        assertTrue(result.isSatisfiable(), "The Petersen graph is 3-colorable");
        assertTrue(isProperColoring(problem, csp, result.getSolution()),
                "Adjacent nodes must receive different colors");
    }

    @Test
    void completeGraphK4IsNotThreeColorable() {
        // K4 (four mutually adjacent nodes) needs four colors, so three is UNSAT.
        List<String> nodes = List.of("A", "B", "C", "D");
        List<int[]> edges = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                edges.add(new int[]{i, j});
            }
        }
        GraphColoringProblem problem = new GraphColoringProblem(nodes, edges, 3);
        CSP<Integer> csp = problem.create();

        SolverResult<Integer> result = new BacktrackingSolver<Integer>().solve(csp);

        assertTrue(result.isUnsatisfiable(), "K4 cannot be colored with only 3 colors");
        assertTrue(result.getSolutions().isEmpty());
    }

    private boolean isProperColoring(GraphColoringProblem problem, CSP<Integer> csp,
                                     Assignment<Integer> solution) {
        List<String> nodes = problem.getNodes();
        for (int[] edge : problem.getEdges()) {
            Variable<Integer> u = csp.getVariable(nodes.get(edge[0]));
            Variable<Integer> v = csp.getVariable(nodes.get(edge[1]));
            if (solution.getValue(u).equals(solution.getValue(v))) {
                return false;
            }
        }
        return true;
    }
}
