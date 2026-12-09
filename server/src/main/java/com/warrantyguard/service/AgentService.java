package com.warrantyguard.service;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Conversational investigation assistant. Every answer is built from "tools" that query the real database
 * (claims, indicators, documents, cases). The optional LLM may only rephrase that evidence - it never supplies facts.
 * Customer names/contact details are deliberately left out of tool output so they are never sent to an external model.
 */
@Service
@RequiredArgsConstructor
public class AgentService {
    private static final Pattern CLAIM_NO = Pattern.compile("CLM-\\d{4}-[A-Z0-9]{6}", Pattern.CASE_INSENSITIVE);
    private static final String SYSTEM_PROMPT = """
        You are the WarrantyGuard investigation assistant for warranty-claims investigators.
        Rules: (1) Use ONLY the EVIDENCE block. If something is not in it, say it is not available. Never invent claims, numbers, dates or documents.
        (2) Risk indicators are signals for human review, not proof of fraud; never accuse a customer. (3) Final decisions belong to authorised humans.
        (4) Be concise, use short bullet points, and keep the claim numbers and reference tags such as [claim:12] from the evidence.""";

    private record ToolResult(String text, List<String> refs) {}

    private final AgentConversationRepository convs;
    private final AgentMessageRepository msgs;
    private final ClaimRepository claims;
    private final ClaimAnalysisRepository analyses;
    private final FraudIndicatorRepository indicators;
    private final ClaimDocumentRepository docs;
    private final InvestigationCaseRepository cases;
    private final AiService ai;
    private final AuditService audit;

    @Transactional
    public AgentConversation create(Long claimId, String title, User user) {
        AgentConversation c = new AgentConversation();
        c.setUser(user);
        if (claimId != null) c.setClaim(claims.findById(claimId).orElseThrow(() -> ApiException.notFound("Claim not found")));
        c.setTitle(title != null && !title.isBlank() ? title : (c.getClaim() != null ? "Investigation of " + c.getClaim().getClaimNumber() : "General investigation chat"));
        convs.save(c);
        audit.log("AGENT_SESSION", "AgentConversation", c.getId(), c.getTitle());
        return c;
    }

    public List<AgentConversation> list(User user) { return convs.findByUserIdOrderByIdDesc(user.getId()); }

    private AgentConversation owned(Long id, User user) {
        AgentConversation c = convs.findById(id).orElseThrow(() -> ApiException.notFound("Conversation not found"));
        if (!c.getUser().getId().equals(user.getId())) throw ApiException.forbidden("Not your conversation");
        return c;
    }

    public List<AgentMessage> messages(Long convId, User user) { owned(convId, user); return msgs.findByConversationIdOrderByIdAsc(convId); }

    @Transactional
    public AgentMessage ask(Long convId, String content, User user) {
        AgentConversation conv = owned(convId, user);
        Claim claim = conv.getClaim();
        Matcher m = CLAIM_NO.matcher(content);
        if (m.find()) {   // a claim number typed in the question switches the session to that claim
            Optional<Claim> found = claims.findByClaimNumberIgnoreCase(m.group());
            if (found.isPresent()) { claim = found.get(); conv.setClaim(claim); convs.save(conv); }
        }
        List<AgentMessage> prior = msgs.findByConversationIdOrderByIdAsc(convId);   // history before this question
        save(conv, MessageRole.USER, content, null, false);

        String q = content.toLowerCase();
        List<ToolResult> results = new ArrayList<>();
        if (claim == null) {
            results.add(has(q, "high risk", "high-risk", "flagged", "riskiest")
                    ? highRisk()
                    : new ToolResult("No claim is selected for this session. Mention a claim number (e.g. CLM-2026-ABC123), start the chat from a claim page, or ask \"show high risk claims\".", List.of()));
        } else {
            boolean any = false;
            if (has(q, "why", "explain", "evidence", "score", "classified", "risk")) { results.add(explain(claim)); any = true; }
            if (has(q, "previous claim", "serial", "history", "same product")) { results.add(serialHistory(claim)); any = true; }
            if (has(q, "duplicate", "invoice", "reused", "photo")) { results.add(duplicates(claim)); any = true; }
            if (has(q, "missing", "document")) { results.add(missingDocs(claim)); any = true; }
            if (has(q, "compare", "versus", "customer")) { results.add(compare(claim)); any = true; }
            if (has(q, "pattern", "similar", "find claims")) { results.add(similar(claim)); any = true; }
            if (has(q, "next", "recommend", "action", "what should")) { results.add(nextSteps(claim)); any = true; }
            if (has(q, "summary", "summarise", "summarize", "report")) { results.add(summary(claim)); any = true; }
            if (!any) results.add(summary(claim));
        }

        String grounded = results.stream().map(ToolResult::text).collect(Collectors.joining("\n\n"));
        List<String> refs = results.stream().flatMap(r -> r.refs().stream()).distinct().toList();

        String answer = grounded;
        boolean usedAi = false;
        Optional<String> llm = ai.complete(SYSTEM_PROMPT, prompt(prior, content, grounded));
        if (llm.isPresent()) { answer = llm.get(); usedAi = true; }
        audit.log("AGENT_QUERY", "AgentConversation", convId, content.length() > 200 ? content.substring(0, 200) : content);
        return save(conv, MessageRole.ASSISTANT, answer, String.join(",", refs), usedAi);
    }

    private String prompt(List<AgentMessage> prior, String question, String evidence) {
        StringBuilder sb = new StringBuilder("CONVERSATION SO FAR:\n");
        int from = Math.max(0, prior.size() - 8);   // only the last few turns keep the prompt small
        for (AgentMessage pm : prior.subList(from, prior.size())) sb.append(pm.getRole()).append(": ").append(pm.getContent().length() > 600 ? pm.getContent().substring(0, 600) : pm.getContent()).append('\n');
        return sb.append("\nINVESTIGATOR QUESTION: ").append(question).append("\n\nEVIDENCE (from the application database):\n").append(evidence).toString();
    }

    private AgentMessage save(AgentConversation conv, MessageRole role, String content, String refs, boolean aiGenerated) {
        AgentMessage m = new AgentMessage();
        m.setConversation(conv); m.setRole(role); m.setContent(content); m.setEvidenceRefs(refs); m.setAiGenerated(aiGenerated);
        return msgs.save(m);
    }

    private boolean has(String q, String... words) { for (String w : words) if (q.contains(w)) return true; return false; }

    // ---------------------------------------- tools (all read-only database queries) ----------------------------------------
    private ToolResult explain(Claim c) {
        List<String> refs = new ArrayList<>(List.of("claim:" + c.getId()));
        StringBuilder sb = new StringBuilder();
        Optional<ClaimAnalysis> a = analyses.findTopByClaimIdOrderByIdDesc(c.getId());
        if (a.isEmpty()) return new ToolResult("Claim " + c.getClaimNumber() + " has not been analysed yet. Run the analysis from the claim page. [claim:" + c.getId() + "]", refs);
        ClaimAnalysis an = a.get();
        sb.append("Claim ").append(c.getClaimNumber()).append(" scored ").append(an.getRiskScore()).append("/100 (").append(an.getRiskCategory()).append("), confidence ").append(an.getConfidence()).append("% [claim:").append(c.getId()).append("].\n");
        List<FraudIndicator> inds = indicators.findByClaimIdOrderByWeightDesc(c.getId());
        if (inds.isEmpty()) sb.append("No indicators were detected.\n");
        for (FraudIndicator i : inds) { sb.append("- ").append(i.getTitle()).append(" (+").append(i.getWeight()).append("): ").append(i.getEvidence()).append(" [indicator:").append(i.getId()).append("]\n"); refs.add("indicator:" + i.getId()); }
        sb.append("Limitations: ").append(an.getLimitations() == null ? "n/a" : an.getLimitations().replace("\n", " "));
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult serialHistory(Claim c) {
        List<Claim> all = claims.findBySerialNumberIgnoreCase(c.getSerialNumber());
        List<String> refs = all.stream().map(x -> "claim:" + x.getId()).collect(Collectors.toList());
        StringBuilder sb = new StringBuilder("Claims recorded for serial " + c.getSerialNumber() + " (" + all.size() + "):\n");
        for (Claim x : all) sb.append("- ").append(x.getClaimNumber()).append(" | ").append(x.getClaimDate()).append(" | ").append(x.getStatus()).append(" | amount ").append(x.getClaimAmount()).append(" | customer #").append(x.getCustomer().getId()).append(" [claim:").append(x.getId()).append("]\n");
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult duplicates(Claim c) {
        List<FraudIndicator> inds = indicators.findByClaimIdOrderByWeightDesc(c.getId()).stream()
                .filter(i -> i.getCode().startsWith("DUPLICATE") || i.getCode().equals("REUSED_PHOTO")).toList();
        List<String> refs = new ArrayList<>(List.of("claim:" + c.getId()));
        if (inds.isEmpty()) return new ToolResult("No duplicate serial, document, invoice or reused-photo indicators exist for " + c.getClaimNumber() + " in the latest analysis. [claim:" + c.getId() + "]", refs);
        StringBuilder sb = new StringBuilder("Duplicate-related indicators for " + c.getClaimNumber() + ":\n");
        for (FraudIndicator i : inds) { sb.append("- ").append(i.getTitle()).append(": ").append(i.getEvidence()).append(" [indicator:").append(i.getId()).append("]\n"); refs.add("indicator:" + i.getId()); }
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult missingDocs(Claim c) {
        List<ClaimDocument> ds = docs.findByClaimIdOrderByIdAsc(c.getId());
        Set<DocType> have = ds.stream().map(ClaimDocument::getDocType).collect(Collectors.toSet());
        List<String> missing = new ArrayList<>();
        if (!have.contains(DocType.INVOICE) && !have.contains(DocType.RECEIPT)) missing.add("invoice or receipt");
        if (!have.contains(DocType.WARRANTY_CERTIFICATE)) missing.add("warranty certificate");
        if (!have.contains(DocType.PRODUCT_PHOTO)) missing.add("product photograph");
        List<String> refs = ds.stream().map(d -> "document:" + d.getId()).collect(Collectors.toList());
        refs.add("claim:" + c.getId());
        String have2 = ds.isEmpty() ? "none" : ds.stream().map(d -> d.getDocType() + " '" + d.getOriginalFilename() + "'" + (d.getOcrStatus() == null ? "" : " (OCR " + d.getOcrStatus() + ")") + " [document:" + d.getId() + "]").collect(Collectors.joining("; "));
        return new ToolResult("Documents on file for " + c.getClaimNumber() + ": " + have2 + ".\nMissing: " + (missing.isEmpty() ? "nothing required is missing" : String.join(", ", missing)) + ".", refs);
    }

    private ToolResult compare(Claim c) {
        List<Claim> mine = claims.findByCustomerIdAndIdNot(c.getCustomer().getId(), c.getId());
        List<String> refs = new ArrayList<>(List.of("claim:" + c.getId()));
        StringBuilder sb = new StringBuilder("This claim " + c.getClaimNumber() + ": amount " + c.getClaimAmount() + ", date " + c.getClaimDate() + ", serial " + c.getSerialNumber() + ".\n");
        sb.append("Other claims by the same customer record (").append(mine.size()).append("):\n");
        for (Claim x : mine) { sb.append("- ").append(x.getClaimNumber()).append(" | ").append(x.getClaimDate()).append(" | amount ").append(x.getClaimAmount()).append(" | serial ").append(x.getSerialNumber()).append(" | ").append(x.getStatus()).append(" [claim:").append(x.getId()).append("]\n"); refs.add("claim:" + x.getId()); }
        if (c.getProduct() != null) {
            List<java.math.BigDecimal> amts = claims.amountsForCategory(c.getProduct().getCategory(), c.getId());
            if (amts.isEmpty()) sb.append("No other claims exist in category '").append(c.getProduct().getCategory()).append("' to compare amounts.");
            else sb.append(String.format(Locale.ROOT, "Category '%s': %d other claims, average amount %.2f.", c.getProduct().getCategory(), amts.size(), amts.stream().mapToDouble(java.math.BigDecimal::doubleValue).average().orElse(0)));
        }
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult similar(Claim c) {
        Set<String> codes = indicators.findByClaimIdOrderByWeightDesc(c.getId()).stream().map(FraudIndicator::getCode).filter(x -> !x.equals("MISSING_DOCUMENTS")).collect(Collectors.toSet());
        if (codes.isEmpty()) return new ToolResult("Claim " + c.getClaimNumber() + " has no substantive indicators to match other claims against.", List.of("claim:" + c.getId()));
        Map<Claim, Set<String>> byClaim = new LinkedHashMap<>();
        for (FraudIndicator i : indicators.findByCodeInAndClaimIdNot(codes, c.getId())) byClaim.computeIfAbsent(i.getClaim(), k -> new TreeSet<>()).add(i.getCode());
        List<String> refs = new ArrayList<>(List.of("claim:" + c.getId()));
        StringBuilder sb = new StringBuilder("Claims sharing indicators with " + c.getClaimNumber() + " (" + String.join(", ", codes) + "):\n");
        if (byClaim.isEmpty()) sb.append("None found.");
        byClaim.entrySet().stream().sorted((a, b) -> b.getValue().size() - a.getValue().size()).limit(10)
                .forEach(e -> { sb.append("- ").append(e.getKey().getClaimNumber()).append(" (score ").append(e.getKey().getRiskScore()).append("): ").append(String.join(", ", e.getValue())).append(" [claim:").append(e.getKey().getId()).append("]\n"); refs.add("claim:" + e.getKey().getId()); });
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult nextSteps(Claim c) {
        Optional<ClaimAnalysis> a = analyses.findTopByClaimIdOrderByIdDesc(c.getId());
        String rec = a.map(ClaimAnalysis::getRecommendations).orElse("Run the analysis first.");
        return new ToolResult("Suggested next investigation steps for " + c.getClaimNumber() + ":\n" + Arrays.stream(rec.split("\n")).map(s -> "- " + s).collect(Collectors.joining("\n")), List.of("claim:" + c.getId()));
    }

    private ToolResult summary(Claim c) {
        List<String> refs = new ArrayList<>(List.of("claim:" + c.getId()));
        StringBuilder sb = new StringBuilder("INVESTIGATION SUMMARY - " + c.getClaimNumber() + "\n");
        sb.append("Status: ").append(c.getStatus()).append(" | Claim date: ").append(c.getClaimDate()).append(" | Amount: ").append(c.getClaimAmount()).append("\n");
        sb.append("Product: ").append(c.getProduct() == null ? "unknown" : c.getProduct().getName()).append(" | Serial: ").append(c.getSerialNumber()).append("\n");
        sb.append("Warranty: ").append(c.getWarranty() == null ? "no register record" : c.getWarranty().getStartDate() + " to " + c.getWarranty().getEndDate()).append("\n");
        sb.append("Risk: ").append(c.getRiskScore() == null ? "not analysed" : c.getRiskScore() + "/100 " + c.getRiskCategory()).append("\n");
        List<FraudIndicator> inds = indicators.findByClaimIdOrderByWeightDesc(c.getId());
        sb.append("Indicators (").append(inds.size()).append("): ").append(inds.isEmpty() ? "none" : inds.stream().map(FraudIndicator::getTitle).collect(Collectors.joining("; "))).append("\n");
        sb.append("Documents: ").append(docs.findByClaimIdOrderByIdAsc(c.getId()).size()).append(" uploaded\n");
        for (InvestigationCase ic : cases.findByClaimIdOrderByIdDesc(c.getId())) { sb.append("Case ").append(ic.getCaseNumber()).append(": ").append(ic.getStatus()).append(ic.getAssignedTo() == null ? " (unassigned)" : " assigned to " + ic.getAssignedTo().getFullName()).append("\n"); }
        sb.append("Note: indicators are signals for human review, not proof of fraud.");
        return new ToolResult(sb.toString(), refs);
    }

    private ToolResult highRisk() {
        List<Claim> top = claims.findTop10ByRiskScoreNotNullOrderByRiskScoreDesc();
        StringBuilder sb = new StringBuilder("Highest-scoring claims:\n");
        top.forEach(x -> sb.append("- ").append(x.getClaimNumber()).append(" | score ").append(x.getRiskScore()).append(" ").append(x.getRiskCategory()).append(" | ").append(x.getStatus()).append(" [claim:").append(x.getId()).append("]\n"));
        if (top.isEmpty()) sb.append("No analysed claims yet.");
        return new ToolResult(sb.toString(), top.stream().map(x -> "claim:" + x.getId()).toList());
    }
}
