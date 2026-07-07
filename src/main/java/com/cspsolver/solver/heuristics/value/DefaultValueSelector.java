package com.cspsolver.solver.heuristics.value;

import com.cspsolver.core.model.Assignment;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Domain;
import com.cspsolver.core.model.Variable;

import java.util.List;
import java.util.Map;

/**
 * Default value selector that returns values in their natural order.
 * Fast and simple - good default when domain sizes are large.
 *
 * @param <T> the type of values in the variable domains
 */
public class DefaultValueSelector<T> implements ValueSelector<T> {

    @Override
    public Iterable<T> orderValues(
            Variable<T> variable,
            Domain<T> domain,
            CSP<T> csp,
            Assignment<T> assignment,
            Map<Variable<T>, Domain<T>> domains) {

        // Snapshot the current values so iteration is stable even as the solver
        // reduces and restores this domain while trying each value. Returning
        // the live domain would alias the iterator to a mutating BitSet.
        List<T> snapshot = domain.getValues();
        return snapshot;
    }

    @Override
    public String getName() {
        return "Default";
    }
}
