package com.connecthub.conversation;

import com.connecthub.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(
        name = "conversations",
        indexes = @Index(name = "idx_conversations_last_activity", columnList = "last_activity_at")
)
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_one_id", nullable = false)
    private AppUser userOne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_two_id", nullable = false)
    private AppUser userTwo;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "conversation_members",
            joinColumns = @JoinColumn(name = "conversation_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"),
            uniqueConstraints = @UniqueConstraint(name = "uk_conversation_member", columnNames = {"conversation_id", "user_id"}))
    private Set<AppUser> members = new LinkedHashSet<>();

    @Column(name = "group_name", length = 80)
    private String groupName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    protected Conversation() {}

    public Conversation(AppUser userOne, AppUser userTwo) {
        if (userOne.getId().equals(userTwo.getId())) {
            throw new IllegalArgumentException("A direct conversation requires two different users.");
        }
        if (userOne.getId() < userTwo.getId()) {
            this.userOne = userOne;
            this.userTwo = userTwo;
        } else {
            this.userOne = userTwo;
            this.userTwo = userOne;
        }
        this.members.add(this.userOne);
        this.members.add(this.userTwo);
    }

    public Conversation(String groupName, Set<AppUser> participants) {
        if (groupName == null || groupName.isBlank() || participants == null || participants.size() < 2) {
            throw new IllegalArgumentException("A group needs a name and at least two participants.");
        }
        var iterator = participants.iterator();
        this.userOne = iterator.next();
        this.userTwo = iterator.next();
        this.members.addAll(participants);
        this.groupName = groupName.trim();
    }

    @PrePersist
    void initializeTimestamps() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (lastActivityAt == null) {
            lastActivityAt = now;
        }
    }

    @PreUpdate
    void updateLastActivityAt() {
        lastActivityAt = Instant.now();
    }

    public void touch() {
        lastActivityAt = Instant.now();
    }

    public boolean hasMember(Long userId) {
        return members.stream().anyMatch(member -> member.getId().equals(userId))
                || (!isGroup() && (userOne.getId().equals(userId) || userTwo.getId().equals(userId)));
    }

    public AppUser otherParticipant(Long userId) {
        if (isGroup()) {
            return getParticipants().stream().filter(member -> !member.getId().equals(userId)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("User is not a member of this conversation."));
        }
        if (userOne.getId().equals(userId)) {
            return userTwo;
        }
        if (userTwo.getId().equals(userId)) {
            return userOne;
        }
        throw new IllegalArgumentException("User is not a member of this conversation.");
    }

    public Long getId() {
        return id;
    }

    public AppUser getUserOne() {
        return userOne;
    }

    public AppUser getUserTwo() {
        return userTwo;
    }

    public Set<AppUser> getMembers() { return members; }
    public Set<AppUser> getParticipants() {
        if (members.isEmpty()) {
            Set<AppUser> legacyMembers = new LinkedHashSet<>();
            legacyMembers.add(userOne);
            legacyMembers.add(userTwo);
            return legacyMembers;
        }
        return members;
    }
    public String getGroupName() { return groupName; }
    public boolean isGroup() { return groupName != null; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }
}
