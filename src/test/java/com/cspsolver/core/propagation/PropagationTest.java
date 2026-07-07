package com.cspsolver.core.propagation;

import com.cspsolver.core.constraint.impl.NotEqual;
import com.cspsolver.core.model.Assignment;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Domain;
import com.cspsolver.core.model.Variable;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Direct unit tests for the AC-3 and forward-checking propagators.
 * These exercise the named algorithms in isolation rather than transitively
 * through the solver.
 */
class PropagationTest {

    @Test
    void ac3ReducesDomainToExpectedSet() {
        // X is fixed to {1}; Y ranges over {1,2,3} with the constraint X != Y.
        // Arc consistency must strip 1 from Y, leaving exactly {2,3}.
        CSP.Builder<Integer> builder = CSP.builder("ac3");
        builder.addVariable("X", Domain.of(1));
        builder.addVariable("Y", Domain.of(1, 2, 3));
        Variable<Integer> x = builder.getVariable("X");
        Variable<Integer> y = builder.getVariable("Y");
        builder.addConstraint(new NotEqual<>(x, y));
        CSP<Integer> csp = builder.build();

        Map<Variable<Integer>, Domain<Integer>> domains = csp.createWorkingDomains();
        PropagationResult result = new AC3Propagator<Integer>().propagate(csp, domains);

        assertFalse(result.isContradiction());
        assertEquals(Set.of(2, 3), new HashSet<>(domains.get(y).getValues()),
                "AC-3 should remove the unsupported value 1 from Y");
        assertEquals(List.of(1), domains.get(x).getValues(), "X should be unchanged");
    }

    @Test
    void forwardCheckingDetectsWipeout() {
        // Y can only be 1; assigning X = 1 under X != Y empties Y's domain.
        CSP.Builder<Integer> builder = CSP.builder("fc");
        builder.addVariable("X", Domain.of(1, 2));
        builder.addVariable("Y", Domain.of(1));
        Variable<Integer> x = builder.getVariable("X");
        Variable<Integer> y = builder.getVariable("Y");
        NotEqual<Integer> constraint = new NotEqual<>(x, y);
        builder.addConstraint(constraint);
        CSP<Integer> csp = builder.build();

        Map<Variable<Integer>, Domain<Integer>> domains = csp.createWorkingDomains();
        Assignment<Integer> assignment = csp.createEmptyAssignment();
        assignment.assign(x, 1);

        PropagationResult result = new ForwardChecker<Integer>()
                .propagateAfterAssignment(x, 1, csp, assignment, domains);

        assertTrue(result.isContradiction(), "Forward checking should detect the domain wipeout");
        assertNotNull(result.getFailedConstraint(), "The wiped-out constraint should be reported");
        assertTrue(domains.get(y).isEmpty(), "Y's domain should be empty");
    }
}
