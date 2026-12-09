package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "agent_conversations") @Getter @Setter
public class AgentConversation extends BaseEntity {
    @ManyToOne @JoinColumn(name = "claim_id") private Claim claim;
    @ManyToOne(optional = false) @JoinColumn(name = "user_id") private User user;
    private String title;
}
