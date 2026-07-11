package com.cspsolver.solver.backtracking;

import com.cspsolver.core.constraint.Constraint;
import com.cspsolver.core.model.Assignment;
import com.cspsolver.core.model.CSP;
import com.cspsolver.core.model.Domain;
import com.cspsolver.core.model.DomainTrail;
import com.cspsolver.core.model.Variable;
import com.cspsolver.core.propagation.AC3Propagator;
import com.cspsolver.core.propagation.PropagationResult;
import com.cspsolver.solver.Solver;
import com.cspsolver.solver.SolverConfiguration;
import com.cspsolver.solver.SolverResult;
import com.cspsolver.solver.metrics.SolverMetrics;
import com.cspsolver.websocket.SolverEventPublisher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Backtracking search solver for Constraint Satisfaction Problems.
 * Supports configurable variable/value ordering heuristics and constraint propagation.
 *
 * @param <T> the type of values in the variable domains
 */
public class BacktrackingSolver<T> implements Solver<T> {

    /**
     * Minimum interval between assignment-carrying PROGRESS events,
     * capping the stream at roughly 30 events per second.
     */
    private static final long PROGRESS_INTERVAL_MS = 34;

    private final SolverConfiguration<T> config;
    private final SolverMetrics metrics;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicBoolean solving = new AtomicBoolean(false);
    private volatile long deadline;
    private long lastProgressMs;

    public BacktrackingSolver() {
        this(SolverConfiguration.defaultConfig());
    }

    public BacktrackingSolver(SolverConfiguration<T> config) {
        this.config = config;
        this.metrics = new SolverMetrics();
    }

    @Override
    public SolverResult<T> solve(CSP<T> csp) {
        // Initialize solving state
        cancelled.set(false);
        solving.set(true);
        metrics.reset();
        deadline = System.currentTimeMillis() + config.getTimeoutMillis();
        lastProgressMs = 0;

        // Reset variable selector state
        config.getVariableSelector().reset();

        // Publish start event
        SolverEventPublisher publisher = config.getEventPublisher();
        String sessionId = publisher != null ? publisher.getSessionId() : null;
        if (publisher != null) {
            publisher.onSolveStarted(sessionId, csp.getNumVariables(), csp.getNumConstraints());
        }

        try {
            // Initialize working domains
            Map<Variable<T>, Domain<T>> domains = csp.createWorkingDomains();

            // Attach a shared trail so search nodes roll back only the domains
            // they actually mutate rather than copying the whole map per node.
            // Preprocessing runs in frame 0, which the trail never rolls back.
            DomainTrail trail = new DomainTrail();
            for (Domain<T> domain : domains.values()) {
                domain.setTrail(trail);
            }

            // AC-3 preprocessing
            if (config.isUseAC3Preprocessing()) {
                AC3Propagator<T> ac3 = new AC3Propagator<>();
                PropagationResult preprocess = ac3.propagate(csp, domains);
                metrics.addArcRevisions(preprocess.getArcRevisions());
                metrics.addDomainReductions(preprocess.getDomainReductions());

                if (preprocess.isContradiction()) {
                    metrics.stop();
                    if (publisher != null) {
                        publisher.onSolveCompleted(sessionId, false, metrics.snapshot());
                    }
                    solving.set(false);
                    return SolverResult.unsatisfiable(metrics.snapshot());
                }
            }

            // Initialize assignment
            Assignment<T> assignment = csp.createEmptyAssignment();
            List<Assignment<T>> solutions = new ArrayList<>();

            // Start backtracking search
            boolean success = backtrack(assignment, domains, trail, csp, solutions, 0, publisher, sessionId);

            metrics.stop();

            if (publisher != null) {
                publisher.onSolveCompleted(sessionId, !solutions.isEmpty(), metrics.snapshot());
            }

            // Determine result status
            if (cancelled.get()) {
                return SolverResult.cancelled(solutions, metrics.snapshot());
            }
            if (isTimedOut()) {
                return SolverResult.timeout(solutions, metrics.snapshot());
            }
            if (solutions.isEmpty()) {
                return SolverResult.unsatisfiable(metrics.snapshot());
            }
            return SolverResult.satisfiable(solutions, metrics.snapshot());

        } catch (Exception e) {
            metrics.stop();
            return SolverResult.error(e.getMessage(), metrics.snapshot());
        } finally {
            solving.set(false);
        }
    }

    /**
     * Recursive backtracking search.
     */
    private boolean backtrack(
            Assignment<T> assignment,
            Map<Variable<T>, Domain<T>> domains,
            DomainTrail trail,
            CSP<T> csp,
            List<Assignment<T>> solutions,
            int depth,
            SolverEventPublisher publisher,
            String sessionId) {

        // Check termination conditions
        if (cancelled.get() || isTimedOut()) {
            return false;
        }

        // Check if complete
        if (assignment.isComplete()) {
            // Propagation alone does not enforce constraints that expose no
            // arcs (e.g. LinearConstraint, TableConstraint under MAC), so a
            // complete assignment must still pass every satisfaction check.
            if (!satisfiesAllConstraints(assignment, csp)) {
                return false;
            }
            solutions.add(assignment.copy());
            metrics.incrementSolutionsFound();

            if (publisher != null) {
                // Unthrottled snapshot so subscribers always receive the full
                // solution board before the SOLUTION_FOUND event.
                publisher.onProgress(sessionId, snapshotAssignments(assignment, csp), metrics.snapshot());
                publisher.onSolutionFound(sessionId, solutions.size(), metrics.snapshot());
            }

            // Return true if we've found enough solutions
            return !config.isFindAllSolutions() || solutions.size() >= config.getMaxSolutions();
        }

        // Select next variable
        List<Variable<T>> unassigned = getUnassignedVariables(assignment, csp);
        Variable<T> var = config.getVariableSelector().select(unassigned, domains, csp, assignment);

        if (var == null) {
            return false;
        }

        Domain<T> domain = domains.get(var);
        if (domain == null || domain.isEmpty()) {
            return false;
        }

        if (publisher != null) {
            publisher.onVariableSelected(sessionId, var.getName(), domain.size(), depth);
        }

        // Get ordered values
        Iterable<T> orderedValues = config.getValueSelector().orderValues(var, domain, csp, assignment, domains);

        // Try each value
        for (T value : orderedValues) {
            // Stop promptly at the deadline rather than grinding through the
            // remaining values of a wide node.
            if (cancelled.get() || isTimedOut()) {
                return false;
            }
            metrics.incrementNodesExplored();

            // Open a trail frame; every domain mutated below (the assignment
            // itself plus any forward-checking reductions) snapshots itself once
            // and is rolled back when the frame ends.
            long parentFrame = trail.currentFrame();
            int frameMark = trail.beginFrame();

            // Make assignment
            assignment.assign(var, value);
            domain.reduceTo(value);

            if (publisher != null) {
                publisher.onValueAssigned(sessionId, var.getName(), value, depth);
                publishProgressThrottled(publisher, sessionId, assignment, csp);
            }

            // Propagate
            PropagationResult propResult = config.getPropagator().propagateAfterAssignment(
                    var, value, csp, assignment, domains
            );
            metrics.addConstraintChecks(propResult.getConstraintChecks());
            metrics.addArcRevisions(propResult.getArcRevisions());
            metrics.addDomainReductions(propResult.getDomainReductions());

            if (!propResult.isContradiction()) {
                // Recurse
                if (backtrack(assignment, domains, trail, csp, solutions, depth + 1, publisher, sessionId)) {
                    return true;
                }
            }

            // Backtrack
            metrics.incrementBacktracks();
            assignment.unassign(var);
            trail.endFrame(frameMark, parentFrame);

            // Record failure for learning heuristics
            if (propResult.isContradiction() && propResult.getFailedConstraint() != null) {
                @SuppressWarnings("unchecked")
                Constraint<T> failedConstraint = (Constraint<T>) propResult.getFailedConstraint();
                config.getVariableSelector().recordFailure(var, failedConstraint);
            }

            if (publisher != null) {
                publisher.onBacktrack(sessionId, var.getName(), depth);
                publishProgressThrottled(publisher, sessionId, assignment, csp);
            }
        }

        return false;
    }

    /**
     * Checks a complete assignment against every constraint in the CSP.
     */
    private boolean satisfiesAllConstraints(Assignment<T> assignment, CSP<T> csp) {
        for (Constraint<T> constraint : csp.getConstraints()) {
            metrics.addConstraintChecks(1);
            if (!constraint.isSatisfied(assignment)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Publishes an assignment-carrying PROGRESS event, throttled to
     * {@link #PROGRESS_INTERVAL_MS} so a fast search cannot flood subscribers.
     * Callers must have already checked that a publisher is attached, so the
     * no-publisher path pays nothing beyond the existing null check.
     */
    private void publishProgressThrottled(SolverEventPublisher publisher, String sessionId,
                                          Assignment<T> assignment, CSP<T> csp) {
        long now = System.currentTimeMillis();
        if (now - lastProgressMs < PROGRESS_INTERVAL_MS) {
            return;
        }
        lastProgressMs = now;
        publisher.onProgress(sessionId, snapshotAssignments(assignment, csp), metrics.snapshot());
    }

    /**
     * Copies the current partial assignment into a name-to-value map for publishing.
     */
    private Map<String, Object> snapshotAssignments(Assignment<T> assignment, CSP<T> csp) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        for (Variable<T> variable : csp.getVariables()) {
            if (assignment.isAssigned(variable)) {
                snapshot.put(variable.getName(), assignment.getValue(variable));
            }
        }
        return snapshot;
    }

    /**
     * Returns all unassigned variables.
     */
    private List<Variable<T>> getUnassignedVariables(Assignment<T> assignment, CSP<T> csp) {
        List<Variable<T>> unassigned = new ArrayList<>();
        for (Variable<T> var : csp.getVariables()) {
            if (!assignment.isAssigned(var)) {
                unassigned.add(var);
            }
        }
        return unassigned;
    }

    /**
     * Checks if the solving deadline has passed.
     */
    private boolean isTimedOut() {
        return System.currentTimeMillis() > deadline;
    }

    @Override
    public void cancel() {
        cancelled.set(true);
    }

    @Override
    public boolean isSolving() {
        return solving.get();
    }

    @Override
    public SolverConfiguration<T> getConfiguration() {
        return config;
    }

    /**
     * Returns the current metrics (may be incomplete if solving is in progress).
     */
    public SolverMetrics getMetrics() {
        return metrics;
    }
}
