/*
MIT License

Copyright (c) 2026-present DevToolsGroup (https://github.com/DevToolsGroup)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/

package org.devtoolsgroup.hitlmcp.web;

import org.devtoolsgroup.hitlmcp.review.Decision;
import org.devtoolsgroup.hitlmcp.review.ReviewEvent;
import org.devtoolsgroup.hitlmcp.review.ReviewRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pushes pending reviews to the browser pages and receives the user's decisions.
 * See the "WebSocket protocol" section of doc/mcp-design.md.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewWebSocketHandler extends TextWebSocketHandler {

    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int BUFFER_SIZE_LIMIT = 64 * 1024 * 1024;

    private final ReviewRegistry registry;
    private final JsonMapper jsonMapper;
    private final UiProperties uiProperties;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // A decision with a long updated result is a big message. Above the limit the container closes the
        // connection (1009, message too big) and the decision is lost; Tomcat's default limit is only 8192.
        // Set per session, so the application's other WebSocket endpoints keep their own limits.
        session.setTextMessageSizeLimit(uiProperties.maxMessageChars());
        // The decorator makes sending thread-safe; broadcasts come from many tool-call threads.
        WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        sessions.put(session.getId(), safe);
        send(safe, new ServerMessage.Snapshot(uiProperties.pageSize(), uiProperties.maxMessageChars(),
                registry.snapshot()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonNode node = jsonMapper.readTree(message.getPayload());
            if (!"decision".equals(node.path("type").asString(null))) {
                log.warn("Ignoring unexpected message: {}", message.getPayload());
                return;
            }
            // The "phase" property selects the type of decision; "type" is ignored as an unknown property.
            // An EXECUTING phase or a missing one is no type of decision: nothing can be decided while the tool runs.
            Decision decision = jsonMapper.treeToValue(node, Decision.class);
            if (decision.id() == null) {
                log.warn("Ignoring decision without id: {}", message.getPayload());
                return;
            }
            if (!registry.decide(decision)) {
                // Not the whole decision: an updated result can be long.
                log.debug("{} for {} ignored (already decided or gone)",
                        decision.getClass().getSimpleName(), decision.id());
            }
        } catch (JacksonException e) {
            log.warn("Ignoring malformed message: {}", message.getPayload());
        }
    }

    @EventListener
    public void onReviewEvent(ReviewEvent event) {
        ServerMessage message = switch (event) {
            case ReviewEvent.Updated updated -> new ServerMessage.Upsert(updated.review());
            case ReviewEvent.Removed removed -> new ServerMessage.Remove(removed.id());
        };
        // Serialized once for all pages: a review can carry a long input or output.
        TextMessage text = toText(message);
        sessions.values().forEach(session -> send(session, text));
    }

    private void send(WebSocketSession session, ServerMessage message) {
        send(session, toText(message));
    }

    /** Written for the interface, so the "type" property is there whatever the runtime class is. */
    private TextMessage toText(ServerMessage message) {
        return new TextMessage(jsonMapper.writerFor(ServerMessage.class).writeValueAsString(message));
    }

    private void send(WebSocketSession session, TextMessage message) {
        try {
            session.sendMessage(message);
        } catch (SessionLimitExceededException e) {
            // The decorator drops every later send but leaves the session open, so the page would never
            // reconnect and never get a fresh snapshot. Closing it makes the page reconnect.
            log.warn("Closing slow WebSocket session {}: {}", session.getId(), e.getMessage());
            try {
                session.close(CloseStatus.SESSION_NOT_RELIABLE);
            } catch (IOException ignored) {
                // The session is being dropped anyway.
            }
        } catch (IOException | IllegalStateException e) {
            log.debug("Cannot send to WebSocket session {}: {}", session.getId(), e.getMessage());
        }
    }
}
