package com.connecthub.message;

import com.connecthub.conversation.Conversation;
import com.connecthub.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "messages", indexes = @Index(
        name = "idx_messages_conversation_sent_at",
        columnList = "conversation_id, sent_at, id"
))
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private AppUser sender;

    @Column(nullable = false, length = 4000)
    private String content;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_message_id")
    private Message replyTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "forwarded_from_message_id")
    private Message forwardedFrom;

    @ElementCollection
    @CollectionTable(name = "message_mentions", joinColumns = @JoinColumn(name = "message_id"))
    @Column(name = "mentioned_user_id", nullable = false)
    private Set<Long> mentionedUserIds = new LinkedHashSet<>();

    @OneToMany(mappedBy = "message")
    private List<ChatAttachment> attachments = new ArrayList<>();

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected Message() {}

    public Message(Conversation conversation, AppUser sender, String content) {
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
    }

    public Message(Conversation conversation, AppUser sender, String content, Message replyTo, Message forwardedFrom,
                   Set<Long> mentionedUserIds) {
        this(conversation, sender, content);
        this.replyTo = replyTo;
        this.forwardedFrom = forwardedFrom;
        this.mentionedUserIds = mentionedUserIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(mentionedUserIds);
    }

    @PrePersist
    void setSentAt() {
        if (sentAt == null) {
            sentAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public AppUser getSender() {
        return sender;
    }

    public String getContent() {
        return content;
    }

    public Message getReplyTo() { return replyTo; }
    public Message getForwardedFrom() { return forwardedFrom; }
    public Set<Long> getMentionedUserIds() { return mentionedUserIds; }
    public List<ChatAttachment> getAttachments() { return attachments; }

    public void addAttachment(ChatAttachment attachment) {
        attachments.add(attachment);
        attachment.attachTo(this);
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public void markRead(Instant timestamp) { this.readAt = timestamp; }
}
