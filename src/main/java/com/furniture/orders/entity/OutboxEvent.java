package com.furniture.orders.entity;

import com.furniture.orders.outbox.domain.OutboxStatus;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name ="outbox_events")
@NoArgsConstructor
@Getter
@Setter
public class OutboxEvent implements Persistable<UUID> {
    @Transient
    private boolean isNew = true;

    @Id
    private UUID eventId;

    @Column(nullable=false)
    private String eventType;
    @Column(nullable=false)
    private Long aggregateId;
    @Column(nullable=false,columnDefinition = "TEXT")
    private String payload;

    @Column(nullable=false)
    private Instant createdAt;
    private Instant publishedAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable=false)
    private OutboxStatus status;

    @Column(nullable=false)
    private int retryCount = 0;

    @PrePersist
    public void prePersistCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public OutboxEvent(String eventType, Long aggregateId, String payload) {
        this.eventType = eventType;
        this.aggregateId = aggregateId;
        this.payload = payload;
        this.eventId  = UUID.randomUUID();
        this.status = OutboxStatus.PENDING;
        createdAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return eventId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    private void notNew() {
        this.isNew = false;
    }
}
