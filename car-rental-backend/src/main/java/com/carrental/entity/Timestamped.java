package com.carrental.entity;

import jakarta.persistence.*;
import java.time.Instant;

@MappedSuperclass
public abstract class Timestamped extends Identified {
    public Instant createdAt;
    public Instant updatedAt;

    @PrePersist
    void create() { createdAt = updatedAt = Instant.now(); }

    @PreUpdate
    void update() { updatedAt = Instant.now(); }
}
