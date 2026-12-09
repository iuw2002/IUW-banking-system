package com.bank.model;

import com.bank.service.SecurityUtil;
import java.time.LocalDateTime;

/**
 * Checking / Current Account with Overdraft Protection.
 */
public class CheckingAccount extends Account {
    private final double overdraftLimit; // e.g. 25000.00

    public CheckingAccount(String accountNumber, String accountHolderName, String nic,
                           String email, String phoneNumber, String address, String dob,
                           String branch, String pinHash, double initialDeposit,
                           double overdraftLimit, LocalDateTime createdAt) {
        super(accountNumber, accountHolderName, nic, email, phoneNumber, address, dob, branch, pinHash, initialDeposit, AccountType.CHECKING, createdAt);
        this.overdraftLimit = overdraftLimit;
    }

    public double getOverdraftLimit() {
        return overdraftLimit;
    }

    @Override
    public boolean canWithdraw(double amount) {
        return (this.balance + overdraftLimit) >= amount;
    }

    @Override
    public String getAccountSummary() {
        return String.format("Checking Account #%s | %s | Balance: %s | Overdraft Limit: %s",
                accountNumber, accountHolderName, SecurityUtil.formatCurrency(balance),
                SecurityUtil.formatCurrency(overdraftLimit));
    }
}
