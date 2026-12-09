package com.bank.service;

import com.bank.model.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Service to persist accounts and transactions to disk without external dependencies.
 */
public class StorageService {
    private final File dataFile;

    public StorageService(String filePath) {
        this.dataFile = new File(filePath);
        File parent = dataFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
    }

    public synchronized void saveAccounts(Map<String, Account> accounts) {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dataFile), StandardCharsets.UTF_8))) {
            writer.println("# BANK_DATA_STORE_V2");
            writer.println("# Format: ACCOUNT|type|accNo|name|nic|email|phone|address|dob|branch|pinHash|balance|extraParam|createdAt");
            writer.println("# Format: TXN|accNo|txnId|type|amount|balanceAfter|timestamp|description");

            for (Account acc : accounts.values()) {
                String extra = "0";
                if (acc instanceof SavingsAccount) {
                    SavingsAccount sa = (SavingsAccount) acc;
                    extra = sa.getAnnualInterestRate() + "," + sa.getMinimumBalance();
                } else if (acc instanceof CheckingAccount) {
                    CheckingAccount ca = (CheckingAccount) acc;
                    extra = String.valueOf(ca.getOverdraftLimit());
                }

                writer.println(String.format("ACCOUNT|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%.2f|%s|%s",
                        acc.getAccountType().name(),
                        escape(acc.getAccountNumber()),
                        escape(acc.getAccountHolderName()),
                        escape(acc.getNic()),
                        escape(acc.getEmail()),
                        escape(acc.getPhoneNumber()),
                        escape(acc.getAddress()),
                        escape(acc.getDob()),
                        escape(acc.getBranch()),
                        acc.getPinHash(),
                        acc.getBalance(),
                        extra,
                        acc.getCreatedAt().toString()
                ));

                for (Transaction txn : acc.getTransactions()) {
                    writer.println(String.format("TXN|%s|%s|%s|%.2f|%.2f|%s|%s",
                            escape(acc.getAccountNumber()),
                            escape(txn.getId()),
                            txn.getType().name(),
                            txn.getAmount(),
                            txn.getBalanceAfter(),
                            txn.getTimestamp().toString(),
                            escape(txn.getDescription())
                    ));
                }
            }
        } catch (IOException e) {
            System.err.println("Error saving bank data: " + e.getMessage());
        }
    }

    public synchronized Map<String, Account> loadAccounts() {
        Map<String, Account> accounts = new LinkedHashMap<>();
        if (!dataFile.exists()) {
            return accounts;
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(dataFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                String[] parts = line.split("\\|", -1);
                if (parts[0].equals("ACCOUNT")) {
                    AccountType type = AccountType.valueOf(parts[1]);
                    String accNo = unescape(parts[2]);
                    String name = unescape(parts[3]);
                    String nic = "";
                    String email = "";
                    String phone = "";
                    String address = "";
                    String dob = "";
                    String branch = "Main Branch";
                    String pinHash = "";
                    double balance = 0;
                    String extra = "";
                    LocalDateTime createdAt = LocalDateTime.now();

                    if (parts.length >= 14) {
                        nic = unescape(parts[4]);
                        email = unescape(parts[5]);
                        phone = unescape(parts[6]);
                        address = unescape(parts[7]);
                        dob = unescape(parts[8]);
                        branch = unescape(parts[9]);
                        pinHash = parts[10];
                        balance = Double.parseDouble(parts[11]);
                        extra = parts[12];
                        createdAt = LocalDateTime.parse(parts[13]);
                    } else if (parts.length >= 10) {
                        // backward compatibility with V1
                        email = unescape(parts[4]);
                        phone = unescape(parts[5]);
                        pinHash = parts[6];
                        balance = Double.parseDouble(parts[7]);
                        extra = parts[8];
                        createdAt = LocalDateTime.parse(parts[9]);
                    }

                    Account acc;
                    if (type == AccountType.SAVINGS) {
                        String[] extraParts = extra.split(",");
                        double rate = Double.parseDouble(extraParts[0]);
                        double minBal = Double.parseDouble(extraParts[1]);
                        acc = new SavingsAccount(accNo, name, nic, email, phone, address, dob, branch, pinHash, 0, rate, minBal, createdAt);
                    } else {
                        double overdraft = Double.parseDouble(extra);
                        acc = new CheckingAccount(accNo, name, nic, email, phone, address, dob, branch, pinHash, 0, overdraft, createdAt);
                    }

                    try {
                        java.lang.reflect.Field balanceField = Account.class.getDeclaredField("balance");
                        balanceField.setAccessible(true);
                        balanceField.set(acc, balance);
                    } catch (Exception ignored) {}

                    accounts.put(accNo, acc);
                } else if (parts[0].equals("TXN") && parts.length >= 8) {
                    String accNo = unescape(parts[1]);
                    String txnId = unescape(parts[2]);
                    TransactionType type = TransactionType.valueOf(parts[3]);
                    double amount = Double.parseDouble(parts[4]);
                    double balanceAfter = Double.parseDouble(parts[5]);
                    LocalDateTime timestamp = LocalDateTime.parse(parts[6]);
                    String description = unescape(parts[7]);

                    Account acc = accounts.get(accNo);
                    if (acc != null) {
                        acc.addHistoricalTransaction(new Transaction(txnId, type, amount, balanceAfter, timestamp, description));
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Warning: Could not parse bank data: " + e.getMessage());
        }

        return accounts;
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("|", "\\p");
    }

    private static String unescape(String s) {
        if (s == null) return "";
        return s.replace("\\p", "|").replace("\\\\", "\\");
    }
}
