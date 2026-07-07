package com.cspsolver.websocket;

import com.cspsolver.websocket.message.SolveCommand;
import com.cspsolver.websocket.message.SolverMessage;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end test of the streamed-solving flow: connects a real STOMP client
 * to the {@code /ws/solver} endpoint, publishes a {@link SolveCommand} to
 * {@code /app/solve}, and verifies the full event stream arrives on
 * {@code /topic/solver/{sessionId}}. This is the same flow the
 * {@code /visualize.html} demo page drives from the browser.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SolverWebSocketIntegrationTest {

    private static final int N = 8;

    @LocalServerPort
    private int port;

    @Test
    void solveCommandStreamsSearchEventsOverStomp() throws Exception {
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());

        ConcurrentLinkedQueue<SolverMessage> received = new ConcurrentLinkedQueue<>();
        CountDownLatch completed = new CountDownLatch(1);

        StompSession session = stompClient
                .connectAsync("ws://localhost:" + port + "/ws/solver", new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);
        try {
            String sessionId = "integration-test";
            session.subscribe("/topic/solver/" + sessionId, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return SolverMessage.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    SolverMessage message = (SolverMessage) payload;
                    received.add(message);
                    if (message.type() == SolverMessage.MessageType.COMPLETED) {
                        completed.countDown();
                    }
                }
            });

            // Give the simple broker a moment to register the subscription
            // before the async solve starts publishing.
            Thread.sleep(300);
            session.send("/app/solve", new SolveCommand(sessionId, N, 10_000L));

            assertTrue(completed.await(15, TimeUnit.SECONDS),
                    "A COMPLETED event should arrive over the real STOMP transport");
        } finally {
            session.disconnect();
            stompClient.stop();
        }

        List<SolverMessage> messages = List.copyOf(received);
        Set<SolverMessage.MessageType> types = messages.stream()
                .map(SolverMessage::type)
                .collect(Collectors.toSet());

        assertTrue(types.contains(SolverMessage.MessageType.STARTED), "STARTED should be streamed");
        assertTrue(types.contains(SolverMessage.MessageType.VALUE_ASSIGNED), "VALUE_ASSIGNED should be streamed");
        assertTrue(types.contains(SolverMessage.MessageType.PROGRESS), "PROGRESS should be streamed");
        assertTrue(types.contains(SolverMessage.MessageType.SOLUTION_FOUND), "SOLUTION_FOUND should be streamed");

        boolean fullBoardStreamed = messages.stream()
                .filter(m -> m.type() == SolverMessage.MessageType.PROGRESS)
                .map(m -> m.data().get("assignments"))
                .anyMatch(a -> a instanceof Map<?, ?> map && map.size() == N);
        assertTrue(fullBoardStreamed,
                "A PROGRESS event carrying the complete assignment should reach the subscriber");
    }
}
