package com.cspsolver.websocket;

import com.cspsolver.core.model.CSP;
import com.cspsolver.problems.NQueensProblem;
import com.cspsolver.solver.SolverConfiguration;
import com.cspsolver.solver.backtracking.BacktrackingSolver;
import com.cspsolver.websocket.message.SolveCommand;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * STOMP entry point for streamed solving.
 *
 * <p>A client publishes a {@link SolveCommand} to {@code /app/solve} and
 * subscribes to {@code /topic/solver/{sessionId}}. The controller attaches a
 * {@link StompSolverEventPublisher} to the solver so every search event is
 * pushed to that topic in real time while the solve runs off the messaging
 * thread.
 */
@Controller
public class SolverWebSocketController {

    private final SimpMessagingTemplate messagingTemplate;

    public SolverWebSocketController(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/solve")
    public void solve(SolveCommand command) {
        String sessionId = (command.sessionId() != null && !command.sessionId().isBlank())
                ? command.sessionId()
                : UUID.randomUUID().toString();
        StompSolverEventPublisher publisher = new StompSolverEventPublisher(messagingTemplate, sessionId);

        // Run off the messaging thread so events stream as the search progresses.
        CompletableFuture.runAsync(() -> runSolve(command, publisher));
    }

    private void runSolve(SolveCommand command, StompSolverEventPublisher publisher) {
        CSP<Integer> csp = new NQueensProblem(command.n()).create();
        SolverConfiguration<Integer> config = SolverConfiguration.<Integer>builder()
                .withMRVDegree()
                .withForwardChecking()
                .withAC3Preprocessing(false)
                .withTimeout(command.timeoutMs())
                .withEventPublisher(publisher)
                .build();
        new BacktrackingSolver<>(config).solve(csp);
    }
}
