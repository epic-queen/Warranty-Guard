package com.warrantyguard.controller;

import com.warrantyguard.entity.Notification;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.NotificationRepository;
import com.warrantyguard.util.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationRepository repo;

    @GetMapping
    public Page<Notification> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return repo.findByUserIdOrderByIdDesc(CurrentUser.get().getId(), PageRequest.of(page, Math.min(size, 100)));
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread() { return Map.of("count", repo.countByUserIdAndReadFlagFalse(CurrentUser.get().getId())); }

    @PostMapping("/{id}/read")
    public Map<String, String> read(@PathVariable Long id) {
        Notification n = repo.findById(id).orElseThrow(() -> ApiException.notFound("Notification not found"));
        if (!n.getUser().getId().equals(CurrentUser.get().getId())) throw ApiException.forbidden("Not your notification");
        n.setReadFlag(true);
        repo.save(n);
        return Map.of("status", "ok");
    }

    @PostMapping("/read-all")
    public Map<String, String> readAll() {
        var list = repo.findByUserIdAndReadFlagFalse(CurrentUser.get().getId());
        list.forEach(n -> n.setReadFlag(true));
        repo.saveAll(list);
        return Map.of("status", "ok");
    }
}
