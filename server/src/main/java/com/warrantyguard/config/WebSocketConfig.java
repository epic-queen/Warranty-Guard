package com.warrantyguard.config;

import com.warrantyguard.repository.UserRepository;
import com.warrantyguard.security.JwtService;
import com.warrantyguard.service.NotificationSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {
    private final NotificationSocketHandler handler;
    private final JwtService jwt;
    private final UserRepository users;
    private final AppProperties props;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/notifications")
                .addInterceptors(new HandshakeInterceptor() {
                    // Browsers cannot set headers on a WebSocket, so the JWT travels as ?token=... and is verified here
                    @Override
                    public boolean beforeHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler h, Map<String, Object> attrs) {
                        if (!(req instanceof ServletServerHttpRequest sr)) return false;
                        String token = sr.getServletRequest().getParameter("token");
                        if (token == null) return false;
                        return jwt.validateAndGetEmail(token).flatMap(users::findByEmailIgnoreCase)
                                .filter(u -> u.isEnabled())
                                .map(u -> { attrs.put("userId", u.getId()); return true; })
                                .orElse(false);
                    }
                    @Override
                    public void afterHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler h, Exception ex) {}
                })
                .setAllowedOrigins(props.getCors().getAllowedOrigins().toArray(new String[0]));
    }
}
