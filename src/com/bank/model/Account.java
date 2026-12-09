package com.bank.model;

import com.bank.service.SecurityUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Abstract Base Class for all Bank Accounts.
 * Demonstrates Abstraction, Encapsulation, and Polymorphism.
 */
public abstract class Account {
    protected final String accountNumber;
    protected String accountHolderName;
    protected String nic;
    protected String email;
    protected String phoneNumber;
    protected String address;
    protected String dob;
    protected String branch;
    protected String pinHash;
    protected double balance;
    protected final AccountType accountType;
    protected final LocalDateTime createdAt;
    protected final List<Transaction> transactions;

    public Account(String accountNumber, String accountHolderName, String nic,
                   String email, String phoneNumber, String address, String dob,
                   String branch, String pinHash, double initialDeposit,
                   AccountType accountType, LocalDateTime createdAt) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Account number cannot be empty.");
        }
        if (accountHolderName == null || accountHolderName.trim().isEmpty()) {
            throw new IllegalArgumentException("Account holder name cannot be empty.");
        }
        if (initialDeposit < 0) {
            throw new IllegalArgumentException("Initial deposit cannot be negative.");
        }

        this.accountNumber = accountNumber.trim();
        this.accountHolderName = accountHolderName.trim();
        this.nic = nic != null ? nic.trim() : "";
        this.email = email != null ? email.trim() : "";
        this.phoneNumber = phoneNumber != null ? phoneNumber.trim() : "";
        this.address = address != null ? address.trim() : "";
        this.dob = dob != null ? dob.trim() : "";
        this.branch = branch != null && !branch.trim().isEmpty() ? branch.trim() : "Main Branch";
        this.pinHash = pinHash;
        this.balance = initialDeposit;
        this.accountType = accountType;
        this.createdAt = (createdAt != null) ? createdAt : LocalDateTime.now();
        this.transactions = new ArrayList<>();

        if (initialDeposit > 0) {
            recordTransaction(TransactionType.DEPOSIT, initialDeposit, "Initial Account Opening Deposit");
        }
    }

    public abstract boolean canWithdraw(double amount);
    public abstract String getAccountSummary();

    public synchronized boolean deposit(double amount, String description) {
        if (amount <= 0) return false;
        this.balance += amount;
        recordTransaction(TransactionType.DEPOSIT, amount, description);
        return true;
    }

    public synchronized boolean withdraw(double amount, String description) {
        if (amount <= 0 || !canWithdraw(amount)) return false;
        this.balance -= amount;
        recordTransaction(TransactionType.WITHDRAWAL, amount, description);
        return true;
    }

    public synchronized void receiveTransfer(double amount, String senderAccountNum) {
        this.balance += amount;
        recordTransaction(TransactionType.TRANSFER_IN, amount, "Received from Acc #" + senderAccountNum);
    }

    public synchronized boolean sendTransfer(double amount, String receiverAccountNum) {
        if (amount <= 0 || !canWithdraw(amount)) return false;
        this.balance -= amount;
        recordTransaction(TransactionType.TRANSFER_OUT, amount, "Transferred to Acc #" + receiverAccountNum);
        return true;
    }

    protected void recordTransaction(TransactionType type, double amount, String description) {
        String txnId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Transaction txn = new Transaction(txnId, type, amount, this.balance, LocalDateTime.now(), description);
        this.transactions.add(txn);
    }

    public void addHistoricalTransaction(Transaction txn) {
        this.transactions.add(txn);
    }

    public boolean validatePin(String rawPin) {
        return SecurityUtil.verifyPin(rawPin, this.pinHash);
    }

    public boolean updatePin(String oldPin, String newPin) {
        if (!validatePin(oldPin) || !SecurityUtil.isValidPinFormat(newPin)) {
            return false;
        }
        this.pinHash = SecurityUtil.hashPin(newPin);
        return true;
    }

    public void upgradePinHash(String newHash) {
        if (newHash != null && !newHash.isEmpty()) {
            this.pinHash = newHash;
        }
    }

    public void updateProfile(String email, String phone, String address) {
        if (email != null) this.email = email.trim();
        if (phone != null) this.phoneNumber = phone.trim();
        if (address != null) this.address = address.trim();
    }

    // Getters
    public String getAccountNumber() { return accountNumber; }
    public String getAccountHolderName() { return accountHolderName; }
    public String getNic() { return nic; }
    public String getEmail() { return email; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getAddress() { return address; }
    public String getDob() { return dob; }
    public String getBranch() { return branch; }
    public String getPinHash() { return pinHash; }
    public double getBalance() { return balance; }
    public AccountType getAccountType() { return accountType; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<Transaction> getTransactions() { return Collections.unmodifiableList(transactions); }
}
