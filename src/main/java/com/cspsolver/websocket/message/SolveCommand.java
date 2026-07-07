package com.cspsolver.websocket.message;

/**
 * Command sent by a client over STOMP to start a streamed solve.
 *
 * <p>The client publishes this to {@code /app/solve} and subscribes to
 * {@code /topic/solver/{sessionId}} to receive {@link SolverMessage} progress
 * events (variable selection, value assignment, backtracks, solutions).
 * N-Queens is used as the streamed problem because its systematic search
 * produces a rich stream of search events.
 */
public record SolveCommand(
        String sessionId,
        int n,
        Long timeoutMs
) {
    public SolveCommand {
        if (timeoutMs == null) {
            timeoutMs = 30_000L;
        }
    }
}
