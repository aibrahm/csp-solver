package com.cspsolver.websocket;

import com.cspsolver.core.model.CSP;
import com.cspsolver.problems.NQueensProblem;
import com.cspsolver.solver.SolverConfiguration;
import com.cspsolver.solver.backtracking.BacktrackingSolver;
import com.cspsolver.websocket.message.SolverMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Verifies that attaching a {@link StompSolverEventPublisher} to a solve pushes
 * real search-progress events to the session's STOMP topic. Full end-to-end
 * STOMP transport is exercised by the broker configuration; here we drive the
 * production publisher directly over a mocked messaging template.
 */
class StompSolverEventPublisherTest {

    @Test
    void solvingWithAttachedPublisherEmitsEvents() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        String sessionId = "session-1";
        StompSolverEventPublisher publisher = new StompSolverEventPublisher(template, sessionId);

        CSP<Integer> csp = new NQueensProblem(6).create();
        SolverConfiguration<Integer> config = SolverConfiguration.<Integer>builder()
                .withMRVDegree()
                .withForwardChecking()
                .withAC3Preprocessing(false)
                .withEventPublisher(publisher)
                .build();

        new BacktrackingSolver<>(config).solve(csp);

        ArgumentCaptor<SolverMessage> captor = ArgumentCaptor.forClass(SolverMessage.class);
        verify(template, atLeast(2)).convertAndSend(eq("/topic/solver/" + sessionId), captor.capture());

        List<SolverMessage> messages = captor.getAllValues();
        Set<SolverMessage.MessageType> types = messages.stream()
                .map(SolverMessage::type)
                .collect(Collectors.toSet());

        assertTrue(types.contains(SolverMessage.MessageType.STARTED),
                "A STARTED event should be published when solving begins");
        assertTrue(types.contains(SolverMessage.MessageType.COMPLETED),
                "A COMPLETED event should be published when solving finishes");
        assertTrue(messages.stream().allMatch(m -> sessionId.equals(m.sessionId())),
                "Every event should carry the session id");
    }

    @Test
    void solvingEmitsProgressCarryingTheFullAssignmentBeforeSolutionFound() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        String sessionId = "session-2";
        StompSolverEventPublisher publisher = new StompSolverEventPublisher(template, sessionId);

        int n = 8;
        CSP<Integer> csp = new NQueensProblem(n).create();
        SolverConfiguration<Integer> config = SolverConfiguration.<Integer>builder()
                .withMRVDegree()
                .withForwardChecking()
                .withAC3Preprocessing(false)
                .withEventPublisher(publisher)
                .build();

        new BacktrackingSolver<>(config).solve(csp);

        ArgumentCaptor<SolverMessage> captor = ArgumentCaptor.forClass(SolverMessage.class);
        verify(template, atLeast(2)).convertAndSend(eq("/topic/solver/" + sessionId), captor.capture());
        List<SolverMessage> messages = captor.getAllValues();

        int solutionIndex = -1;
        int completeProgressIndex = -1;
        for (int i = 0; i < messages.size(); i++) {
            SolverMessage message = messages.get(i);
            if (message.type() == SolverMessage.MessageType.SOLUTION_FOUND && solutionIndex < 0) {
                solutionIndex = i;
            }
            if (message.type() == SolverMessage.MessageType.PROGRESS && completeProgressIndex < 0) {
                Object assignments = message.data().get("assignments");
                if (assignments instanceof Map<?, ?> map && map.size() == n) {
                    completeProgressIndex = i;
                    for (int row = 0; row < n; row++) {
                        assertTrue(map.containsKey("Q" + row),
                                "The full-assignment PROGRESS event should place every queen");
                    }
                }
            }
        }

        assertTrue(solutionIndex >= 0, "A SOLUTION_FOUND event should be published");
        assertTrue(completeProgressIndex >= 0,
                "A PROGRESS event carrying the complete assignment should be published");
        assertTrue(completeProgressIndex < solutionIndex,
                "The full-assignment PROGRESS event should precede SOLUTION_FOUND");
    }
}
