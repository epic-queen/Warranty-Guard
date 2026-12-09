package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Thin wrapper over Spring AI. Returns empty when AI is disabled or the call fails, so callers fall back to database-only answers. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {
    private final ObjectProvider<ChatModel> modelProvider;
    private final AppProperties props;

    public boolean enabled() { return props.getAi().isEnabled(); }

    public Optional<String> complete(String system, String user) {
        if (!enabled()) return Optional.empty();
        ChatModel model = modelProvider.getIfAvailable();
        if (model == null) return Optional.empty();
        try {
            String out = ChatClient.create(model).prompt().system(system).user(user).call().content();
            return Optional.ofNullable(out).filter(s -> !s.isBlank());
        } catch (Exception e) {
            log.warn("LLM call failed, falling back to database answer: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
