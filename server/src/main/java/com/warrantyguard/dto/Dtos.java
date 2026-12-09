package com.warrantyguard.dto;

import com.warrantyguard.entity.Enums.*;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Request/response payload shapes. Using records (not entities) as input prevents mass-assignment attacks. */
public final class Dtos {
    private Dtos() {}

    public record RegisterRequest(@NotBlank @Size(max = 120) String fullName, @NotBlank @Email String email,
                                  @NotBlank @Size(min = 8, max = 100, message = "Password must be at least 8 characters") String password,
                                  String phone, String address, String city, String region, String postalCode) {}
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record UserInfo(Long id, String fullName, String email, Role role, Long customerId) {}
    public record AuthResponse(String token, UserInfo user) {}
    public record ForgotRequest(@NotBlank @Email String email) {}
    public record ResetRequest(@NotBlank String token, @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    public record CustomerDto(@NotBlank String name, String email, String phone, String address, String city, String region, String postalCode) {}
    public record ProductDto(@NotBlank String name, @NotBlank String category, String brand, String model) {}
    public record WarrantyDto(@NotNull Long productId, Long customerId, @NotBlank String serialNumber, LocalDate purchaseDate,
                              @NotNull LocalDate startDate, @NotNull LocalDate endDate, String coverageType) {}

    public record ClaimRequest(Long customerId, @NotBlank String serialNumber, Long productId, LocalDate purchaseDate, LocalDate damageDate,
                               @NotBlank @Size(max = 2000) String failureDescription, @Size(max = 2000) String damageDetails,
                               @NotNull @DecimalMin("0.0") BigDecimal claimAmount, String serviceCenter, LocalDate claimDate) {}
    public record StatusRequest(@NotNull ClaimStatus status, String comment) {}
    public record DocVerifyRequest(String invoiceNumber, LocalDate invoiceDate, BigDecimal amount) {}

    /** What a CUSTOMER is allowed to see about a claim: no risk score, no indicators, no internal notes. */
    public record CustomerClaimView(Long id, String claimNumber, String serialNumber, String productName, ClaimStatus status,
                                    LocalDate claimDate, BigDecimal claimAmount, String failureDescription, LocalDate warrantyEnd) {}

    public record CaseRequest(@NotNull Long claimId, Long assignedToId, String priority, LocalDate dueDate) {}
    public record AssignRequest(@NotNull Long investigatorId) {}
    public record NoteRequest(@NotBlank @Size(max = 4000) String content) {}
    public record EvidenceRequest(@NotBlank @Size(max = 1000) String description, Long documentId) {}
    public record FindingsRequest(@NotBlank @Size(max = 8000) String findings) {}
    public record ConclusionRequest(@NotBlank @Size(max = 8000) String conclusion) {}
    public record ApprovalRequest(@NotNull ApprovalDecision decision, @Size(max = 2000) String comments) {}

    public record ConversationRequest(Long claimId, String title) {}
    public record MessageRequest(@NotBlank @Size(max = 2000) String content) {}

    public record AdminCreateUser(@NotBlank String fullName, @NotBlank @Email String email, @NotBlank @Size(min = 8) String password, @NotNull Role role) {}
    public record AdminUpdateUser(Role role, Boolean enabled) {}
}
