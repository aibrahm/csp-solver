package com.cspsolver.core.model;

import java.util.ArrayList;

/**
 * A trail of domains mutated during backtracking search.
 *
 * <p>Backtracking search needs to undo the domain reductions made at a search
 * node when it backtracks. Copying every variable's domain at every node is
 * O(variables) allocation per node and dominates the cost of large instances.
 * The trail records only the domains actually touched by propagation and rolls
 * back exactly those, using each {@link Domain}'s cheap checkpoint/rollback.
 *
 * <p>A <em>frame</em> corresponds to one value attempt at one search node. When
 * a domain is first mutated within a frame it snapshots itself and registers on
 * the trail. {@link #endFrame} rolls back every domain registered since the
 * frame began, restoring the state that existed when the frame started.
 */
public final class DomainTrail {

    private final ArrayList<Domain<?>> touched = new ArrayList<>();
    private long frameCounter = 0;
    private long currentFrame = 0;

    /**
     * Returns the identifier of the frame currently being trailed.
     * Frame 0 is the initial (pre-search) frame and is never rolled back.
     */
    public long currentFrame() {
        return currentFrame;
    }

    /**
     * Begins a new frame and returns a marker for later rollback.
     * The marker must be passed back to {@link #endFrame}.
     */
    public int beginFrame() {
        currentFrame = ++frameCounter;
        return touched.size();
    }

    /**
     * Registers a domain as touched in the current frame.
     * Called by {@link Domain} the first time it mutates within a frame.
     */
    void register(Domain<?> domain) {
        touched.add(domain);
    }

    /**
     * Rolls back every domain touched since the given marker and restores the
     * enclosing frame identifier.
     *
     * @param marker      the value returned by the matching {@link #beginFrame}
     * @param parentFrame the frame identifier that was current before that frame
     */
    public void endFrame(int marker, long parentFrame) {
        for (int i = touched.size() - 1; i >= marker; i--) {
            touched.get(i).rollback();
            touched.remove(i);
        }
        currentFrame = parentFrame;
    }
}
