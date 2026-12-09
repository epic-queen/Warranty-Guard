package com.warrantyguard.entity;

/** All enumerations in one holder class to keep the entity package small. */
public final class Enums {
    private Enums() {}
    public enum Role { ADMIN, INVESTIGATOR, CLAIMS_OFFICER, MANAGER, CUSTOMER }
    public enum ClaimStatus { SUBMITTED, UNDER_REVIEW, INVESTIGATION_REQUIRED, DOCUMENTS_PENDING, APPROVED, REJECTED, ESCALATED, CLOSED }
    public enum RiskCategory { LOW, MEDIUM, HIGH, CRITICAL }
    public enum Severity { LOW, MEDIUM, HIGH }
    public enum CaseStatus { OPEN, IN_PROGRESS, ESCALATED, PENDING_APPROVAL, CLOSED }
    public enum DocType { INVOICE, RECEIPT, WARRANTY_CERTIFICATE, PRODUCT_PHOTO, REPAIR_BILL, SERVICE_REPORT, OTHER }
    public enum ApprovalDecision { APPROVE_CLAIM, REJECT_CLAIM, RETURN_FOR_REVIEW }
    public enum MessageRole { USER, ASSISTANT }
}
