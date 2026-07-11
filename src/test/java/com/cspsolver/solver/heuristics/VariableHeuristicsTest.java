package com.cspsolver.solver.heuristics;

import com.cspsolver.core.constraint.impl.NotEqual;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Domain;
import com.cspsolver.core.model.Variable;
import com.cspsolver.solver.heuristics.variable.DomWDegSelector;
import com.cspsolver.solver.heuristics.variable.MRVSelector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Direct unit tests for the variable-ordering heuristics.
 */
class VariableHeuristicsTest {

    @Test
    void mrvSelectsMinimumDomainVariable() {
        // Domains of size 3, 1 and 2 respectively; MRV must pick B (size 1).
        CSP.Builder<Integer> builder = CSP.builder("mrv");
        builder.addVariable("A", Domain.of(1, 2, 3));
        builder.addVariable("B", Domain.of(1));
        builder.addVariable("C", Domain.of(1, 2));
        CSP<Integer> csp = builder.build();

        Map<Variable<Integer>, Domain<Integer>> domains = csp.createWorkingDomains();
        Variable<Integer> selected = new MRVSelector<Integer>()
                .select(csp.getVariables(), domains, csp, csp.createEmptyAssignment());

        assertEquals("B", selected.getName(), "MRV should select the smallest-domain variable");
    }

    @Test
    void domWDegIncrementsWeightAndShiftsSelection() {
        // Two symmetric branches: A-P and B-Q, all domains equal. With flat
        // weights the tie resolves to A. Charging failures to the B-Q constraint
        // raises B's weighted degree so Dom/WDeg switches its choice to B.
        CSP.Builder<Integer> builder = CSP.builder("wdeg");
        builder.addVariable("A", Domain.of(1, 2, 3));
        builder.addVariable("B", Domain.of(1, 2, 3));
        builder.addVariable("P", Domain.of(1, 2, 3));
        builder.addVariable("Q", Domain.of(1, 2, 3));
        Variable<Integer> a = builder.getVariable("A");
        Variable<Integer> b = builder.getVariable("B");
        Variable<Integer> p = builder.getVariable("P");
        Variable<Integer> q = builder.getVariable("Q");
        NotEqual<Integer> cA = new NotEqual<>(a, p);
        NotEqual<Integer> cB = new NotEqual<>(b, q);
        builder.addConstraint(cA);
        builder.addConstraint(cB);
        CSP<Integer> csp = builder.build();

        Map<Variable<Integer>, Domain<Integer>> domains = csp.createWorkingDomains();
        List<Variable<Integer>> unassigned = List.of(a, b, p, q);
        DomWDegSelector<Integer> selector = new DomWDegSelector<>();

        assertEquals(1.0, selector.getWeight(cB), "Weights start at the base value");
        assertEquals(a, selector.select(unassigned, domains, csp, csp.createEmptyAssignment()),
                "With flat weights the first tied variable (A) is chosen");

        double before = selector.getWeight(cB);
        selector.recordFailure(b, cB);
        assertEquals(2.0, selector.getWeight(cB),
                "The first recorded failure must raise the weight above the default");
        selector.recordFailure(b, cB);
        selector.recordFailure(b, cB);
        double after = selector.getWeight(cB);

        assertTrue(after > before, "Each failure increments the constraint weight");
        assertEquals(4.0, after, "Three failures on top of the initial weight of 1.0 give 4.0");
        assertEquals(b, selector.select(unassigned, domains, csp, csp.createEmptyAssignment()),
                "The higher weighted degree should shift selection to B");
    }
}
