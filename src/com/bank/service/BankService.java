package com.bank.service;

import com.bank.model.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Main service class handling banking operations.
 */
public class BankService {
    public static final int MAX_FAILED_ATTEMPTS = 3;
    public static final long LOCKOUT_DURATION_MS = 60_000L;

    private final Map<String, Account> accounts = new ConcurrentHashMap<>();
    private final Map<String, Integer> failedAttempts = new ConcurrentHashMap<>();
    private final Map<String, Long> lockedUntilMillis = new ConcurrentHashMap<>();
    private final StorageService storageService;
    private long accountSequence = 1001000;

    public BankService(StorageService storageService) {
        this.storageService = storageService;
        loadData();
    }

    private void loadData() {
        Map<String, Account> loaded = storageService.loadAccounts();
        if (!loaded.isEmpty()) {
            accounts.putAll(loaded);
            for (String accNo : loaded.keySet()) {
                try {
                    long val = Long.parseLong(accNo);
                    if (val >= accountSequence) {
                        accountSequence = val + 1;
                    }
                } catch (NumberFormatException ignored) {}
            }
        } else {
            seedDemoAccounts();
        }
    }

    private void seedDemoAccounts() {
        createSavingsAccount("S.W.M. Induru Udakara Wanninayaka", "200115802341", "induru.wanninayaka@gmail.com", "0771234567",
                "No. 45, Temple Road, Kurunegala", "2001-05-18", "Kurunegala Branch", "12345678", 75000.0, 0.05, 1000.0);
        createCheckingAccount("S.W.M. Induru Udakara Wanninayaka", "200115802341", "induru.wanninayaka@gmail.com", "0771234567",
                "No. 45, Temple Road, Kurunegala", "2001-05-18", "Kurunegala Branch", "12345678", 50000.0, 25000.0);
    }

    private synchronized String generateNextAccountNumber() {
        return String.valueOf(++accountSequence);
    }

    public synchronized SavingsAccount createSavingsAccount(String name, String nic, String email, String phone,
                                                            String address, String dob, String branch,
                                                            String rawPin, double initialDeposit,
                                                            double annualInterestRate, double minBalance) {
        if (!SecurityUtil.isValidPinFormat(rawPin)) {
            throw new IllegalArgumentException("PIN must be exactly 8 numeric digits.");
        }
        String accNo = generateNextAccountNumber();
        String pinHash = SecurityUtil.hashPin(rawPin);
        SavingsAccount account = new SavingsAccount(accNo, name, nic, email, phone, address, dob, branch, pinHash,
                initialDeposit, annualInterestRate, minBalance, null);
        accounts.put(accNo, account);
        persist();
        return account;
    }

    // Overload for backward compatibility
    public synchronized SavingsAccount createSavingsAccount(String name, String email, String phone,
                                                            String rawPin, double initialDeposit,
                                                            double annualInterestRate, double minBalance) {
        return createSavingsAccount(name, "", email, phone, "", "", "Main Branch", rawPin, initialDeposit, annualInterestRate, minBalance);
    }

    public synchronized CheckingAccount createCheckingAccount(String name, String nic, String email, String phone,
                                                              String address, String dob, String branch,
                                                              String rawPin, double initialDeposit,
                                                              double overdraftLimit) {
        if (!SecurityUtil.isValidPinFormat(rawPin)) {
            throw new IllegalArgumentException("PIN must be exactly 8 numeric digits.");
        }
        String accNo = generateNextAccountNumber();
        String pinHash = SecurityUtil.hashPin(rawPin);
        CheckingAccount account = new CheckingAccount(accNo, name, nic, email, phone, address, dob, branch, pinHash,
                initialDeposit, overdraftLimit, null);
        accounts.put(accNo, account);
        persist();
        return account;
    }

    // Overload for backward compatibility
    public synchronized CheckingAccount createCheckingAccount(String name, String email, String phone,
                                                              String rawPin, double initialDeposit,
                                                              double overdraftLimit) {
        return createCheckingAccount(name, "", email, phone, "", "", "Main Branch", rawPin, initialDeposit, overdraftLimit);
    }

    public boolean isAccountLocked(String accountNumber) {
        if (accountNumber == null) return false;
        String key = accountNumber.trim();
        Long lockedUntil = lockedUntilMillis.get(key);
        if (lockedUntil == null) return false;
        if (System.currentTimeMillis() >= lockedUntil) {
            lockedUntilMillis.remove(key);
            failedAttempts.remove(key);
            return false;
        }
        return true;
    }

    public long getRemainingLockSeconds(String accountNumber) {
        if (accountNumber == null) return 0;
        Long lockedUntil = lockedUntilMillis.get(accountNumber.trim());
        if (lockedUntil == null) return 0;
        long diff = lockedUntil - System.currentTimeMillis();
        return diff > 0 ? (diff + 999) / 1000 : 0;
    }

    public int getRemainingAttempts(String accountNumber) {
        if (accountNumber == null) return MAX_FAILED_ATTEMPTS;
        int fails = failedAttempts.getOrDefault(accountNumber.trim(), 0);
        return Math.max(0, MAX_FAILED_ATTEMPTS - fails);
    }

    public Account authenticate(String accountNumber, String rawPin) {
        if (accountNumber == null || rawPin == null) {
            return null;
        }
        String key = accountNumber.trim();
        if (isAccountLocked(key)) {
            return null;
        }
        Account account = accounts.get(key);
        String trimmedPin = rawPin.trim();
        if (account != null && account.validatePin(trimmedPin)) {
            failedAttempts.remove(key);
            lockedUntilMillis.remove(key);
            // Upgrade legacy SHA-256 hash to salted PBKDF2-HMAC-SHA256 automatically
            if (SecurityUtil.isLegacyHash(account.getPinHash())) {
                account.upgradePinHash(SecurityUtil.hashPin(trimmedPin));
                persist();
            }
            return account;
        }
        if (account != null) {
            int fails = failedAttempts.getOrDefault(key, 0) + 1;
            failedAttempts.put(key, fails);
            if (fails >= MAX_FAILED_ATTEMPTS) {
                lockedUntilMillis.put(key, System.currentTimeMillis() + LOCKOUT_DURATION_MS);
            }
        }
        return null;
    }

    public Account getAccount(String accountNumber) {
        if (accountNumber == null) return null;
        return accounts.get(accountNumber.trim());
    }

    public Collection<Account> getAllAccounts() {
        return Collections.unmodifiableCollection(accounts.values());
    }

    public boolean deposit(String accountNumber, double amount, String description) {
        Account account = getAccount(accountNumber);
        if (account == null || amount <= 0) {
            return false;
        }
        boolean success = account.deposit(amount, description);
        if (success) {
            persist();
        }
        return success;
    }

    public boolean withdraw(String accountNumber, double amount, String description) {
        Account account = getAccount(accountNumber);
        if (account == null || amount <= 0) {
            return false;
        }
        boolean success = account.withdraw(amount, description);
        if (success) {
            persist();
        }
        return success;
    }

    public boolean transferFunds(String fromAccNum, String toAccNum, double amount, String remarks) {
        if (fromAccNum == null || toAccNum == null || fromAccNum.equals(toAccNum) || amount <= 0) {
            return false;
        }

        Account sender = getAccount(fromAccNum);
        Account recipient = getAccount(toAccNum);

        if (sender == null || recipient == null) {
            return false;
        }

        Account firstLock = fromAccNum.compareTo(toAccNum) < 0 ? sender : recipient;
        Account secondLock = fromAccNum.compareTo(toAccNum) < 0 ? recipient : sender;

        synchronized (firstLock) {
            synchronized (secondLock) {
                if (!sender.canWithdraw(amount)) {
                    return false;
                }
                boolean debited = sender.sendTransfer(amount, toAccNum + (remarks != null && !remarks.isEmpty() ? " (" + remarks + ")" : ""));
                if (debited) {
                    recipient.receiveTransfer(amount, fromAccNum + (remarks != null && !remarks.isEmpty() ? " (" + remarks + ")" : ""));
                    persist();
                    return true;
                }
                return false;
            }
        }
    }

    public boolean updatePin(String accountNumber, String oldPin, String newPin) {
        Account account = getAccount(accountNumber);
        if (account == null) {
            return false;
        }
        boolean ok = account.updatePin(oldPin, newPin);
        if (ok) {
            persist();
        }
        return ok;
    }

    public boolean updateProfile(String accountNumber, String email, String phone, String address) {
        Account account = getAccount(accountNumber);
        if (account == null) {
            return false;
        }
        account.updateProfile(email, phone, address);
        persist();
        return true;
    }

    public int applyMonthlyInterestToAllSavings() {
        int count = 0;
        for (Account acc : accounts.values()) {
            if (acc instanceof SavingsAccount) {
                ((SavingsAccount) acc).applyMonthlyInterest();
                count++;
            }
        }
        if (count > 0) {
            persist();
        }
        return count;
    }

    public double getTotalBankReserves() {
        double total = 0.0;
        for (Account acc : accounts.values()) {
            total += acc.getBalance();
        }
        return total;
    }

    public void persist() {
        storageService.saveAccounts(accounts);
    }
}
