package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.CaseStatus;
import com.warrantyguard.service.InvestigationService;
import com.warrantyguard.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cases")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')")
public class InvestigationController {
    private final InvestigationService service;

    @GetMapping
    public List<InvestigationCase> list(@RequestParam(defaultValue = "false") boolean mine, @RequestParam(required = false) CaseStatus status) {
        return service.list(mine, status, CurrentUser.get());
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public InvestigationCase create(@Valid @RequestBody CaseRequest r) { return service.create(r, CurrentUser.get()); }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) { return service.detail(id); }

    @PostMapping("/{id}/assign")
    public InvestigationCase assign(@PathVariable Long id, @Valid @RequestBody AssignRequest r) { return service.assign(id, r.investigatorId(), CurrentUser.get()); }

    @PostMapping("/{id}/notes")
    public InvestigationNote note(@PathVariable Long id, @Valid @RequestBody NoteRequest r) { return service.addNote(id, r, CurrentUser.get()); }

    @PostMapping("/{id}/evidence")
    public InvestigationEvidence evidence(@PathVariable Long id, @Valid @RequestBody EvidenceRequest r) { return service.addEvidence(id, r, CurrentUser.get()); }

    @PutMapping("/{id}/findings")
    public InvestigationCase findings(@PathVariable Long id, @Valid @RequestBody FindingsRequest r) { return service.setFindings(id, r, CurrentUser.get()); }

    @PostMapping("/{id}/escalate")
    public InvestigationCase escalate(@PathVariable Long id) { return service.escalate(id, CurrentUser.get()); }

    @PostMapping("/{id}/conclude")
    public InvestigationCase conclude(@PathVariable Long id, @Valid @RequestBody ConclusionRequest r) { return service.conclude(id, r, CurrentUser.get()); }

    /** Only managers/admins: the human decision that actually approves or rejects the claim. */
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    @PostMapping("/{id}/approval")
    public InvestigationCase approval(@PathVariable Long id, @Valid @RequestBody ApprovalRequest r) { return service.approve(id, r, CurrentUser.get()); }
}
