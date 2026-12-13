package com.connecthub.message;

import com.connecthub.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "message_read_receipts", uniqueConstraints = @UniqueConstraint(
        name = "uk_message_read_receipt", columnNames = {"message_id", "reader_id"}))
public class MessageReadReceipt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reader_id", nullable = false)
    private AppUser reader;
    @Column(name = "read_at", nullable = false)
    private Instant readAt;

    protected MessageReadReceipt() {}
    public MessageReadReceipt(Message message, AppUser reader, Instant readAt) {
        this.message = message;
        this.reader = reader;
        this.readAt = readAt;
    }
}
