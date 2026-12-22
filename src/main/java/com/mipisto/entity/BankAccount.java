package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** An account reachable through a {@link BankConnection}. */
@Entity
@Table(name = "bank_account")
public class BankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "connection_id", nullable = false)
    private BankConnection connection;

    /** Enable Banking account ID; changes with every new session. */
    @Column(nullable = false, unique = true, length = 64)
    private String uid;

    /** Stable fingerprint of the account across sessions (from Enable Banking). */
    @Column(name = "identification_hash")
    private String identificationHash;

    /** e.g. ES12 **** **** **** 3456 — the full IBAN is never stored. */
    @Column(name = "iban_masked", length = 40)
    private String ibanMasked;

    private String name;

    @Column(length = 3)
    private String currency;

    /** Latest balance from the bank; null until the first successful refresh. */
    @Column(precision = 15, scale = 2)
    private BigDecimal balance;

    @Column(name = "balance_currency", length = 3)
    private String balanceCurrency;

    @Column(name = "balance_updated_at")
    private Instant balanceUpdatedAt;

    /** Last day up to which transactions were read and stored; null until the first sync. */
    @Column(name = "last_synced_on")
    private LocalDate lastSyncedOn;

    protected BankAccount() {
    }

    public BankAccount(String uid, String identificationHash, String ibanMasked, String name, String currency) {
        this.uid = uid;
        this.identificationHash = identificationHash;
        this.ibanMasked = ibanMasked;
        this.name = name;
        this.currency = currency;
    }

    void setConnection(BankConnection connection) {
        this.connection = connection;
    }

    public Long getId() {
        return id;
    }

    public BankConnection getConnection() {
        return connection;
    }

    public String getUid() {
        return uid;
    }

    public String getIdentificationHash() {
        return identificationHash;
    }

    public String getIbanMasked() {
        return ibanMasked;
    }

    public String getName() {
        return name;
    }

    public String getCurrency() {
        return currency;
    }

    public void updateBalance(BigDecimal balance, String currency, Instant updatedAt) {
        this.balance = balance;
        this.balanceCurrency = currency;
        this.balanceUpdatedAt = updatedAt;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getBalanceCurrency() {
        return balanceCurrency;
    }

    public LocalDate getLastSyncedOn() {
        return lastSyncedOn;
    }

    /** After a reconnect: the next sync goes on from where the same account was left. */
    public void continueFrom(LocalDate lastSyncedOn) {
        this.lastSyncedOn = lastSyncedOn;
    }

    public Instant getBalanceUpdatedAt() {
        return balanceUpdatedAt;
    }
}
