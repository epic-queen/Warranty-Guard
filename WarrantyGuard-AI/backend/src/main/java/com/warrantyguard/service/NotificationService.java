package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.entity.Enums.Role;
import com.warrantyguard.entity.Notification;
import com.warrantyguard.entity.User;
import com.warrantyguard.repository.NotificationRepository;
import com.warrantyguard.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/** Saves in-app notifications, pushes them live over WebSocket and optionally e-mails them. */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository repo;
    private final UserRepository users;
    private final NotificationSocketHandler socket;
    private final ObjectProvider<JavaMailSender> mail;   // absent unless spring.mail.host is configured
    private final AppProperties props;

    public void notifyUser(User user, String type, String message, String link) {
        if (user == null) return;
        Notification n = new Notification();
        n.setUser(user);
        n.setType(type);
        n.setMessage(message.length() > 480 ? message.substring(0, 480) : message);
        n.setLink(link);
        repo.save(n);

        Map<String, Object> payload = new HashMap<>();
        payload.put("id", n.getId());
        payload.put("type", type);
        payload.put("message", n.getMessage());
        payload.put("link", link);
        socket.push(user.getId(), payload);
        email(user, type, n.getMessage());
    }

    public void notifyRoles(String type, String message, String link, Role... roles) {
        for (User u : users.findByRoleInAndEnabledTrue(java.util.Arrays.asList(roles))) notifyUser(u, type, message, link);
    }

    private void email(User user, String type, String message) {
        JavaMailSender sender = mail.getIfAvailable();
        if (!props.getMail().isEnabled() || sender == null) return;
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(props.getMail().getFrom());
            m.setTo(user.getEmail());
            m.setSubject("[WarrantyGuard] " + type.replace('_', ' '));
            m.setText(message);
            sender.send(m);
        } catch (Exception e) { log.warn("E-mail not sent to {}: {}", user.getEmail(), e.getMessage()); }
    }
}
