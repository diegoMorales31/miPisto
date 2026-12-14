package com.mipisto.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** One bank login (an Enable Banking session) and the accounts it gave access to. */
@Entity
@Table(name = "bank_connection")
public class BankConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "aspsp_name", nullable = false, length = 100)
    private String aspspName;

    @Column(name = "aspsp_country", nullable = false, length = 2)
    private String aspspCountry;

    /** Random value sent to the bank and checked on the callback. */
    @Column(nullable = false, unique = true, length = 64)
    private String state;

    @Column(name = "session_id", unique = true, length = 64)
    private String sessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ConnectionStatus status;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "authorized_at")
    private Instant authorizedAt;

    @OneToMany(mappedBy = "connection", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BankAccount> accounts = new ArrayList<>();

    protected BankConnection() {
    }

    public BankConnection(String aspspName, String aspspCountry, String state) {
        this.aspspName = aspspName;
        this.aspspCountry = aspspCountry;
        this.state = state;
        this.status = ConnectionStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void activate(String sessionId, Instant validUntil, Instant authorizedAt) {
        this.sessionId = sessionId;
        this.validUntil = validUntil;
        this.status = ConnectionStatus.ACTIVE;
        this.authorizedAt = authorizedAt;
    }

    public void fail() {
        this.status = ConnectionStatus.FAILED;
    }

    /** The bank ended access early (Enable Banking answered EXPIRED_SESSION or similar). */
    public void markExpired() {
        this.status = ConnectionStatus.EXPIRED;
    }

    public void replace() {
        this.status = ConnectionStatus.REPLACED;
    }

    public void addAccount(BankAccount account) {
        account.setConnection(this);
        accounts.add(account);
    }

    public boolean isUsable(Instant now) {
        return status == ConnectionStatus.ACTIVE && validUntil != null && validUntil.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public String getAspspName() {
        return aspspName;
    }

    public String getAspspCountry() {
        return aspspCountry;
    }

    public String getState() {
        return state;
    }

    public String getSessionId() {
        return sessionId;
    }

    public ConnectionStatus getStatus() {
        return status;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAuthorizedAt() {
        return authorizedAt;
    }

    public List<BankAccount> getAccounts() {
        return accounts;
    }
}
