package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.service.AgentService;
import com.warrantyguard.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')")
public class AgentController {
    private final AgentService agent;

    @PostMapping("/conversations")
    public AgentConversation create(@RequestBody ConversationRequest r) { return agent.create(r.claimId(), r.title(), CurrentUser.get()); }

    @GetMapping("/conversations")
    public List<AgentConversation> list() { return agent.list(CurrentUser.get()); }

    @GetMapping("/conversations/{id}/messages")
    public List<AgentMessage> messages(@PathVariable Long id) { return agent.messages(id, CurrentUser.get()); }

    @PostMapping("/conversations/{id}/messages")
    public AgentMessage ask(@PathVariable Long id, @Valid @RequestBody MessageRequest r) { return agent.ask(id, r.content(), CurrentUser.get()); }
}
