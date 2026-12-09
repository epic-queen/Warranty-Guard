package com.warrantyguard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps the open WebSocket connections per user id and pushes JSON notifications to them in real time. */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationSocketHandler extends TextWebSocketHandler {
    private final ObjectMapper mapper;
    private final Map<Long, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Object uid = session.getAttributes().get("userId");   // placed there by the handshake interceptor after JWT validation
        if (uid instanceof Long id) sessions.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object uid = session.getAttributes().get("userId");
        if (uid instanceof Long id && sessions.containsKey(id)) sessions.get(id).remove(session);
    }

    public void push(Long userId, Object payload) {
        Set<WebSocketSession> set = sessions.get(userId);
        if (set == null || set.isEmpty()) return;
        try {
            TextMessage msg = new TextMessage(mapper.writeValueAsString(payload));
            for (WebSocketSession s : set) {
                try { synchronized (s) { if (s.isOpen()) s.sendMessage(msg); } }   // a session is not thread-safe for sending
                catch (Exception e) { log.debug("WebSocket send failed: {}", e.getMessage()); }
            }
        } catch (Exception e) { log.warn("Could not serialise notification: {}", e.getMessage()); }
    }
}
