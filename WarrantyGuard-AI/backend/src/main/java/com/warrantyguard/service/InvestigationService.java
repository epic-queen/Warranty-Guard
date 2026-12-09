package com.warrantyguard.service;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Case workspace: create, assign, annotate, escalate, conclude and (by a manager) approve and close. */
@Service
@RequiredArgsConstructor
public class InvestigationService {
    private final InvestigationCaseRepository cases;
    private final InvestigationNoteRepository notes;
    private final InvestigationEvidenceRepository evidence;
    private final ApprovalRepository approvals;
    private final ClaimRepository claims;
    private final UserRepository users;
    private final ClaimDocumentRepository docs;
    private final FraudIndicatorRepository indicators;
    private final ClaimAnalysisRepository analyses;
    private final ClaimHistoryService history;
    private final NotificationService notifications;
    private final AuditService audit;

    private static final String ALNUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public InvestigationCase get(Long id) { return cases.findById(id).orElseThrow(() -> ApiException.notFound("Case not found")); }

    public List<InvestigationCase> list(boolean mine, CaseStatus status, User actor) {
        List<InvestigationCase> all = mine ? cases.findByAssignedToIdOrderByIdDesc(actor.getId()) : cases.findAllByOrderByIdDesc();
        return status == null ? all : all.stream().filter(c -> c.getStatus() == status).toList();
    }

    /** Investigators may only modify cases assigned to them; managers/admins may modify any open case. */
    private void assertCanWork(InvestigationCase c, User u) {
        if (c.getStatus() == CaseStatus.CLOSED) throw ApiException.conflict("This case is closed and can no longer be modified");
        if (u.getRole() == Role.MANAGER || u.getRole() == Role.ADMIN) return;
        if (u.getRole() == Role.INVESTIGATOR && c.getAssignedTo() != null && c.getAssignedTo().getId().equals(u.getId())) return;
        throw ApiException.forbidden("Only the assigned investigator or a manager can modify this case");
    }

    @Transactional
    public InvestigationCase create(CaseRequest r, User actor) {
        Claim claim = claims.findById(r.claimId()).orElseThrow(() -> ApiException.notFound("Claim not found"));
        if (cases.existsByClaimIdAndStatusNot(claim.getId(), CaseStatus.CLOSED)) throw ApiException.conflict("An open investigation case already exists for this claim");
        InvestigationCase c = new InvestigationCase();
        c.setCaseNumber(nextNumber());
        c.setClaim(claim);
        c.setCreatedBy(actor);
        c.setPriority(r.priority() == null || r.priority().isBlank() ? "MEDIUM" : r.priority().toUpperCase());
        c.setDueDate(r.dueDate());
        User assignee = null;
        if (r.assignedToId() != null) assignee = investigator(r.assignedToId());
        else if (actor.getRole() == Role.INVESTIGATOR) assignee = actor;   // an investigator creating a case takes it
        c.setAssignedTo(assignee);
        c.setStatus(assignee == null ? CaseStatus.OPEN : CaseStatus.IN_PROGRESS);
        cases.save(c);

        if (claim.getStatus() != ClaimStatus.APPROVED && claim.getStatus() != ClaimStatus.REJECTED && claim.getStatus() != ClaimStatus.CLOSED) {
            claim.setStatus(ClaimStatus.INVESTIGATION_REQUIRED);
            claims.save(claim);
        }
        history.record(claim, "CASE_CREATED", c.getCaseNumber() + (assignee == null ? " (unassigned)" : " assigned to " + assignee.getFullName()));
        audit.log("CASE_CREATE", "InvestigationCase", c.getId(), c.getCaseNumber());
        if (assignee != null) notifications.notifyUser(assignee, "CASE_ASSIGNED", "Case " + c.getCaseNumber() + " was assigned to you", "/cases/" + c.getId());
        return c;
    }

    private User investigator(Long id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Investigator not found"));
        if (u.getRole() != Role.INVESTIGATOR || !u.isEnabled()) throw ApiException.badRequest("Selected user is not an active investigator");
        return u;
    }

    @Transactional
    public InvestigationCase assign(Long id, Long investigatorId, User actor) {
        InvestigationCase c = get(id);
        if (c.getStatus() == CaseStatus.CLOSED) throw ApiException.conflict("Case is closed");
        // an investigator may only assign to themselves (take ownership); officers/managers/admins may assign anyone
        if (actor.getRole() == Role.INVESTIGATOR && !actor.getId().equals(investigatorId)) throw ApiException.forbidden("Investigators can only assign cases to themselves");
        User assignee = investigator(investigatorId);
        c.setAssignedTo(assignee);
        if (c.getStatus() == CaseStatus.OPEN) c.setStatus(CaseStatus.IN_PROGRESS);
        cases.save(c);
        history.record(c.getClaim(), "CASE_ASSIGNED", c.getCaseNumber() + " -> " + assignee.getFullName());
        audit.log("CASE_ASSIGN", "InvestigationCase", id, assignee.getEmail());
        notifications.notifyUser(assignee, "CASE_ASSIGNED", "Case " + c.getCaseNumber() + " was assigned to you", "/cases/" + id);
        return c;
    }

    @Transactional
    public InvestigationNote addNote(Long id, NoteRequest r, User actor) {
        InvestigationCase c = get(id);
        assertCanWork(c, actor);
        InvestigationNote n = new InvestigationNote();
        n.setInvestigationCase(c); n.setAuthor(actor); n.setContent(r.content().trim());
        notes.save(n);
        history.record(c.getClaim(), "INVESTIGATION_NOTE", "Note added on " + c.getCaseNumber());
        audit.log("CASE_NOTE", "InvestigationCase", id, null);
        return n;
    }

    @Transactional
    public InvestigationEvidence addEvidence(Long id, EvidenceRequest r, User actor) {
        InvestigationCase c = get(id);
        assertCanWork(c, actor);
        InvestigationEvidence e = new InvestigationEvidence();
        e.setInvestigationCase(c); e.setDescription(r.description().trim()); e.setAddedBy(actor);
        if (r.documentId() != null) {
            ClaimDocument d = docs.findById(r.documentId()).orElseThrow(() -> ApiException.notFound("Document not found"));
            if (!d.getClaim().getId().equals(c.getClaim().getId())) throw ApiException.badRequest("Document belongs to a different claim");
            e.setDocument(d);
        }
        evidence.save(e);
        audit.log("CASE_EVIDENCE", "InvestigationCase", id, r.description());
        return e;
    }

    @Transactional
    public InvestigationCase setFindings(Long id, FindingsRequest r, User actor) {
        InvestigationCase c = get(id);
        assertCanWork(c, actor);
        c.setFindings(r.findings().trim());
        cases.save(c);
        history.record(c.getClaim(), "FINDINGS_RECORDED", "Findings updated on " + c.getCaseNumber());
        audit.log("CASE_FINDINGS", "InvestigationCase", id, null);
        return c;
    }

    @Transactional
    public InvestigationCase escalate(Long id, User actor) {
        InvestigationCase c = get(id);
        assertCanWork(c, actor);
        c.setStatus(CaseStatus.ESCALATED);
        c.getClaim().setStatus(ClaimStatus.ESCALATED);
        claims.save(c.getClaim());
        cases.save(c);
        history.record(c.getClaim(), "CASE_ESCALATED", c.getCaseNumber() + " escalated to manager by " + actor.getFullName());
        audit.log("CASE_ESCALATE", "InvestigationCase", id, null);
        notifications.notifyRoles("CASE_ESCALATED", "Case " + c.getCaseNumber() + " has been escalated for your review", "/cases/" + id, Role.MANAGER);
        return c;
    }

    /** Investigator records the final conclusion and sends the case to a manager. */
    @Transactional
    public InvestigationCase conclude(Long id, ConclusionRequest r, User actor) {
        InvestigationCase c = get(id);
        assertCanWork(c, actor);
        c.setConclusion(r.conclusion().trim());
        c.setStatus(CaseStatus.PENDING_APPROVAL);
        cases.save(c);
        history.record(c.getClaim(), "CONCLUSION_SUBMITTED", c.getCaseNumber() + " submitted for manager approval");
        audit.log("CASE_CONCLUDE", "InvestigationCase", id, null);
        notifications.notifyRoles("APPROVAL_PENDING", "Case " + c.getCaseNumber() + " is awaiting your approval", "/cases/" + id, Role.MANAGER);
        return c;
    }

    /** The only code path that can approve or reject a claim after investigation - always a human manager decision. */
    @Transactional
    public InvestigationCase approve(Long id, ApprovalRequest r, User manager) {
        InvestigationCase c = get(id);
        if (c.getStatus() != CaseStatus.PENDING_APPROVAL && c.getStatus() != CaseStatus.ESCALATED) throw ApiException.conflict("Case must be escalated or pending approval");
        if (r.decision() == ApprovalDecision.REJECT_CLAIM && (r.comments() == null || r.comments().isBlank()))
            throw ApiException.badRequest("A written justification is required to reject a claim");
        Approval a = new Approval();
        a.setInvestigationCase(c); a.setManager(manager); a.setDecision(r.decision()); a.setComments(r.comments());
        approvals.save(a);

        Claim claim = c.getClaim();
        switch (r.decision()) {
            case APPROVE_CLAIM -> { claim.setStatus(ClaimStatus.APPROVED); c.setStatus(CaseStatus.CLOSED); c.setClosedAt(Instant.now()); }
            case REJECT_CLAIM -> { claim.setStatus(ClaimStatus.REJECTED); c.setStatus(CaseStatus.CLOSED); c.setClosedAt(Instant.now()); }
            case RETURN_FOR_REVIEW -> { claim.setStatus(ClaimStatus.INVESTIGATION_REQUIRED); c.setStatus(CaseStatus.IN_PROGRESS); }
        }
        claim.setUpdatedAt(Instant.now());
        claims.save(claim);
        cases.save(c);
        history.record(claim, "MANAGER_DECISION", r.decision() + " by " + manager.getFullName() + (r.comments() == null ? "" : " | " + r.comments()));
        audit.log("CASE_APPROVAL", "InvestigationCase", id, r.decision().name());

        String msg = "Case " + c.getCaseNumber() + ": manager decision " + r.decision().name().replace('_', ' ');
        notifications.notifyUser(c.getAssignedTo(), "MANAGER_DECISION", msg, "/cases/" + id);
        if (c.getCreatedBy() != null && (c.getAssignedTo() == null || !c.getCreatedBy().getId().equals(c.getAssignedTo().getId())))
            notifications.notifyUser(c.getCreatedBy(), "MANAGER_DECISION", msg, "/cases/" + id);
        if (c.getStatus() == CaseStatus.CLOSED) {
            notifications.notifyRoles("CASE_CLOSED", "Case " + c.getCaseNumber() + " has been closed", "/cases/" + id, Role.ADMIN);
            for (User u : users.findByCustomerId(claim.getCustomer().getId()))
                notifications.notifyUser(u, "CLAIM_STATUS", "Your claim " + claim.getClaimNumber() + " is now: " + claim.getStatus().name(), "/claims/" + claim.getId());
        }
        return c;
    }

    public Map<String, Object> detail(Long id) {
        InvestigationCase c = get(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("case", c);
        m.put("notes", notes.findByInvestigationCaseIdOrderByIdAsc(id));
        m.put("evidence", evidence.findByInvestigationCaseIdOrderByIdAsc(id));
        m.put("approvals", approvals.findByInvestigationCaseIdOrderByIdDesc(id));
        m.put("indicators", indicators.findByClaimIdOrderByWeightDesc(c.getClaim().getId()));
        m.put("analysis", analyses.findTopByClaimIdOrderByIdDesc(c.getClaim().getId()).orElse(null));
        m.put("documents", docs.findByClaimIdOrderByIdAsc(c.getClaim().getId()));
        return m;
    }

    private String nextNumber() {
        String n;
        do {
            StringBuilder sb = new StringBuilder("INV-" + java.time.LocalDate.now().getYear() + "-");
            for (int i = 0; i < 6; i++) sb.append(ALNUM.charAt(ThreadLocalRandom.current().nextInt(ALNUM.length())));
            n = sb.toString();
        } while (cases.existsByCaseNumber(n));
        return n;
    }
}
