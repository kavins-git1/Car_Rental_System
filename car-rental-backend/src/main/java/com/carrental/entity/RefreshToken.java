package com.carrental.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken extends Identified {
    public Long userId;
    public String tokenHash;
    public Instant expiresAt;
    public String family;
    public boolean revoked;
}
