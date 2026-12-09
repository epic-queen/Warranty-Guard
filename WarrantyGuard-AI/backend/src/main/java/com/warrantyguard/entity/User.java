package com.warrantyguard.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.warrantyguard.entity.Enums.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity @Table(name = "users") @Getter @Setter
public class User extends BaseEntity {
    @Column(nullable = false) private String fullName;
    @Column(nullable = false, unique = true) private String email;
    // @JsonIgnore guarantees the hash and reset token can never be serialised into an API response
    @JsonIgnore @Column(nullable = false) private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private Role role;
    private boolean enabled = true;
    // Only set for CUSTOMER users: links the login to the customer record whose claims they may see
    @ManyToOne @JoinColumn(name = "customer_id") private Customer customer;
    @JsonIgnore private String resetToken;
    @JsonIgnore private Instant resetTokenExpiry;
    private Instant lastLoginAt;
}
