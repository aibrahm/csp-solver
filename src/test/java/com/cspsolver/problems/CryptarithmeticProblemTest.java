package com.cspsolver.problems;

import com.cspsolver.core.model.Assignment;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Variable;
import com.cspsolver.solver.SolverConfiguration;
import com.cspsolver.solver.SolverResult;
import com.cspsolver.solver.backtracking.BacktrackingSolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the cryptarithmetic problem model and its interaction with the solver.
 */
class CryptarithmeticProblemTest {

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testSendMoreMoney_UniqueSolution() {
        // SEND + MORE = MONEY has exactly one valid answer once leading
        // letters are barred from zero: 9567 + 1085 = 10652.
        CSP<Integer> csp = CryptarithmeticProblem.sendMoreMoney().create();

        SolverConfiguration<Integer> config = SolverConfiguration.<Integer>builder()
                .withMRVDegree()
                .withForwardChecking()
                .withAC3Preprocessing(true)
                .findSolutions(50)
                .build();

        BacktrackingSolver<Integer> solver = new BacktrackingSolver<>(config);
        SolverResult<Integer> result = solver.solve(csp);

        assertTrue(result.isSatisfiable(), "SEND + MORE = MONEY should be satisfiable");
        assertEquals(1, result.getSolutionCount(), "The puzzle has exactly one solution");

        Assignment<Integer> solution = result.getSolution();
        assertEquals(9, value(csp, solution, "S"));
        assertEquals(5, value(csp, solution, "E"));
        assertEquals(6, value(csp, solution, "N"));
        assertEquals(7, value(csp, solution, "D"));
        assertEquals(1, value(csp, solution, "M"));
        assertEquals(0, value(csp, solution, "O"));
        assertEquals(8, value(csp, solution, "R"));
        assertEquals(2, value(csp, solution, "Y"));
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testSendMoreMoney_MacYieldsOnlyValidSolutions() {
        // LinearConstraint exposes no arcs, so MAC propagation alone never
        // enforces the equation. The solver must still reject complete
        // assignments that violate it.
        CSP<Integer> csp = CryptarithmeticProblem.sendMoreMoney().create();

        SolverConfiguration<Integer> config = SolverConfiguration.<Integer>builder()
                .withMRVDegree()
                .withAC3()
                .withAC3Preprocessing(true)
                .build();

        BacktrackingSolver<Integer> solver = new BacktrackingSolver<>(config);
        SolverResult<Integer> result = solver.solve(csp);

        for (Assignment<Integer> solution : result.getSolutions()) {
            assertValidSendMoreMoney(csp, solution);
        }
        assertTrue(result.isSatisfiable(), "SEND + MORE = MONEY should be satisfiable under MAC");
    }

    private void assertValidSendMoreMoney(CSP<Integer> csp, Assignment<Integer> solution) {
        int s = value(csp, solution, "S");
        int e = value(csp, solution, "E");
        int n = value(csp, solution, "N");
        int d = value(csp, solution, "D");
        int m = value(csp, solution, "M");
        int o = value(csp, solution, "O");
        int r = value(csp, solution, "R");
        int y = value(csp, solution, "Y");

        int send = 1000 * s + 100 * e + 10 * n + d;
        int more = 1000 * m + 100 * o + 10 * r + e;
        int money = 10000 * m + 1000 * o + 100 * n + 10 * e + y;

        assertEquals(money, send + more,
                "Solution must satisfy the arithmetic: " + send + " + " + more + " != " + money);
        assertNotEquals(0, s, "Leading letter S cannot be 0");
        assertNotEquals(0, m, "Leading letter M cannot be 0");

        Set<Integer> digits = new HashSet<>();
        for (int digit : new int[]{s, e, n, d, m, o, r, y}) {
            assertTrue(digits.add(digit), "Letters must map to distinct digits");
        }
    }

    private int value(CSP<Integer> csp, Assignment<Integer> solution, String name) {
        Variable<Integer> var = csp.getVariable(name);
        assertNotNull(var, "Variable " + name + " should exist");
        Integer value = solution.getValue(var);
        assertNotNull(value, "Variable " + name + " should be assigned");
        return value;
    }
}
