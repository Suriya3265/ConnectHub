package com.connecthub.message;

import com.connecthub.user.AppUser;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "message_reactions", uniqueConstraints = @UniqueConstraint(
        name = "uk_message_reactions_message_user_emoji",
        columnNames = {"message_id", "user_id", "emoji"}
))
public class MessageReaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @jakarta.persistence.Column(nullable = false, length = 16)
    private String emoji;

    protected MessageReaction() {}

    public MessageReaction(Message message, AppUser user, String emoji) {
        this.message = message;
        this.user = user;
        this.emoji = emoji;
    }

    public Long getId() { return id; }
    public Message getMessage() { return message; }
    public AppUser getUser() { return user; }
    public String getEmoji() { return emoji; }
}
