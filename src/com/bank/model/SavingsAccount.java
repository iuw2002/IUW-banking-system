package com.bank.model;

import com.bank.service.SecurityUtil;
import java.time.LocalDateTime;

/**
 * SavingsAccount represents an interest-earning deposit account with minimum balance restriction.
 */
public class SavingsAccount extends Account {
    private final double annualInterestRate; // e.g. 0.05 for 5%
    private final double minimumBalance;      // e.g. 1000.00

    public SavingsAccount(String accountNumber, String accountHolderName, String nic,
                          String email, String phoneNumber, String address, String dob,
                          String branch, String pinHash, double initialDeposit,
                          double annualInterestRate, double minimumBalance, LocalDateTime createdAt) {
        super(accountNumber, accountHolderName, nic, email, phoneNumber, address, dob, branch, pinHash, initialDeposit, AccountType.SAVINGS, createdAt);
        this.annualInterestRate = annualInterestRate;
        this.minimumBalance = minimumBalance;
    }

    public double getAnnualInterestRate() {
        return annualInterestRate;
    }

    public double getMinimumBalance() {
        return minimumBalance;
    }

    @Override
    public boolean canWithdraw(double amount) {
        return (this.balance - amount) >= minimumBalance;
    }

    public synchronized double applyMonthlyInterest() {
        if (this.balance <= 0) return 0.0;
        double monthlyInterest = (this.balance * annualInterestRate) / 12.0;
        this.balance += monthlyInterest;
        recordTransaction(TransactionType.INTEREST, monthlyInterest, 
                String.format("Monthly Interest Credited (%.2f%% p.a.)", annualInterestRate * 100));
        return monthlyInterest;
    }

    @Override
    public String getAccountSummary() {
        return String.format("Savings Account #%s | %s | Balance: %s | Min Bal: %s | Interest: %.1f%%",
                accountNumber, accountHolderName, SecurityUtil.formatCurrency(balance),
                SecurityUtil.formatCurrency(minimumBalance), annualInterestRate * 100);
    }
}
