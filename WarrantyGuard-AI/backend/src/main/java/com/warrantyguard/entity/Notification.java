package com.warrantyguard.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "notifications") @Getter @Setter
public class Notification extends BaseEntity {
    @JsonIgnore @ManyToOne(optional = false) @JoinColumn(name = "user_id") private User user;
    @Column(nullable = false, length = 40) private String type;
    @Column(nullable = false, length = 500) private String message;
    private String link;
    // "read" is a reserved word in MySQL, so the column is called read_flag
    private boolean readFlag;
}
