package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.MessageRole;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "agent_messages") @Getter @Setter
public class AgentMessage extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "conversation_id") private AgentConversation conversation;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) private MessageRole role;
    @Column(nullable = false, columnDefinition = "TEXT") private String content;
    // Comma separated pointers (claim:12,indicator:44) proving which DB rows the answer is based on
    @Column(length = 1000) private String evidenceRefs;
    private boolean aiGenerated;
}
