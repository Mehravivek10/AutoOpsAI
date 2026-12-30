package com.autoops.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "auth_rate_windows")
public class AuthRateWindow {
    @Id
    private String bucket;
    private int attempts;
    private Instant expiresAt;
}
