package com.bank.ui;

import com.bank.model.*;
import com.bank.service.BankService;
import com.bank.service.SecurityUtil;

import java.util.Collection;
import java.util.List;
import java.util.Scanner;

/**
 * Interactive Terminal / Console User Interface for the Banking System.
 */
public class ConsoleUI {
    private final BankService bankService;
    private final Scanner scanner;

    public ConsoleUI(BankService bankService) {
        this.bankService = bankService;
        this.scanner = new Scanner(System.in);
    }

    public void start() {
        boolean running = true;
        while (running) {
            printHeader("IUW BANKING - MAIN MENU");
            System.out.println("  1. >> Login to Account");
            System.out.println("  2. >> Open New Account");
            System.out.println("  3. >> Bank Manager / Admin Overview");
            System.out.println("  4. >> Exit");
            System.out.print("\nSelect an option [1-4]: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1":
                    handleLogin();
                    break;
                case "2":
                    handleOpenAccount();
                    break;
                case "3":
                    handleAdminOverview();
                    break;
                case "4":
                    System.out.println("\nThank you for using IUW Banking System. Goodbye!");
                    running = false;
                    break;
                default:
                    System.out.println("\n[!] Invalid selection. Please enter a number between 1 and 4.");
            }
        }
    }

    private void handleLogin() {
        printHeader("ACCOUNT LOGIN");
        System.out.print("Enter Account Number : ");
        String accNo = scanner.nextLine().trim();

        System.out.print("Enter 8-digit PIN    : ");
        String pin = scanner.nextLine().trim();

        Account account = bankService.authenticate(accNo, pin);
        if (account == null) {
            System.out.println("\n[!] Authentication Failed: Invalid Account Number or PIN.");
            pause();
            return;
        }

        System.out.println("\n[✓] Welcome back, " + account.getAccountHolderName() + "!");
        runAccountSession(account);
    }

    private void runAccountSession(Account account) {
        boolean sessionActive = true;
        while (sessionActive) {
            printHeader("ACCOUNT DASHBOARD - " + account.getAccountNumber());
            System.out.println("Holder  : " + account.getAccountHolderName());
            System.out.println("Type    : " + account.getAccountType().getDisplayName());
            System.out.println("Balance : " + SecurityUtil.formatCurrency(account.getBalance()));
            System.out.println("------------------------------------------------------");
            System.out.println("  1. View Account Summary & Limits");
            System.out.println("  2. Deposit Funds");
            System.out.println("  3. Withdraw Funds");
            System.out.println("  4. Transfer Money to Another Account");
            System.out.println("  5. View Transaction History (Mini-Statement)");
            System.out.println("  6. Change Security PIN");
            System.out.println("  7. Logout");
            System.out.print("\nChoose an option [1-7]: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1":
                    showAccountDetails(account);
                    break;
                case "2":
                    performDeposit(account);
                    break;
                case "3":
                    performWithdraw(account);
                    break;
                case "4":
                    performTransfer(account);
                    break;
                case "5":
                    showTransactionHistory(account);
                    break;
                case "6":
                    performChangePin(account);
                    break;
                case "7":
                    System.out.println("\nLogging out... Have a great day!");
                    sessionActive = false;
                    break;
                default:
                    System.out.println("\n[!] Invalid choice.");
            }
        }
    }

    private void showAccountDetails(Account account) {
        printHeader("ACCOUNT DETAILS");
        System.out.println("Account Number  : " + account.getAccountNumber());
        System.out.println("Holder Name     : " + account.getAccountHolderName());
        System.out.println("Email           : " + (account.getEmail().isEmpty() ? "N/A" : account.getEmail()));
        System.out.println("Phone           : " + (account.getPhoneNumber().isEmpty() ? "N/A" : account.getPhoneNumber()));
        System.out.println("Account Type    : " + account.getAccountType().getDisplayName());
        System.out.println("Current Balance : " + SecurityUtil.formatCurrency(account.getBalance()));

        if (account instanceof SavingsAccount) {
            SavingsAccount sa = (SavingsAccount) account;
            System.out.println("Annual Interest : " + (sa.getAnnualInterestRate() * 100) + "% per year");
            System.out.println("Minimum Balance : " + SecurityUtil.formatCurrency(sa.getMinimumBalance()));
        } else if (account instanceof CheckingAccount) {
            CheckingAccount ca = (CheckingAccount) account;
            System.out.println("Overdraft Limit : " + SecurityUtil.formatCurrency(ca.getOverdraftLimit()));
            System.out.println("Max Available   : " + SecurityUtil.formatCurrency(ca.getBalance() + ca.getOverdraftLimit()));
        }
        System.out.println("Total Transactions: " + account.getTransactions().size());
        pause();
    }

    private void performDeposit(Account account) {
        printHeader("DEPOSIT FUNDS");
        System.out.print("Enter amount to deposit (LKR): ");
        double amount = readDoubleInput();
        if (amount <= 0) {
            System.out.println("[!] Deposit amount must be greater than 0.");
            pause();
            return;
        }

        System.out.print("Enter remark / note (optional): ");
        String note = scanner.nextLine().trim();
        if (note.isEmpty()) {
            note = "Cash Deposit";
        }

        boolean ok = bankService.deposit(account.getAccountNumber(), amount, note);
        if (ok) {
            System.out.println("\n[✓] Successfully deposited " + SecurityUtil.formatCurrency(amount));
            System.out.println("    New Balance: " + SecurityUtil.formatCurrency(account.getBalance()));
        } else {
            System.out.println("\n[!] Deposit operation failed.");
        }
        pause();
    }

    private void performWithdraw(Account account) {
        printHeader("WITHDRAW FUNDS");
        System.out.println("Current Balance: " + SecurityUtil.formatCurrency(account.getBalance()));
        System.out.print("Enter amount to withdraw (LKR): ");
        double amount = readDoubleInput();
        if (amount <= 0) {
            System.out.println("[!] Withdrawal amount must be greater than 0.");
            pause();
            return;
        }

        if (!account.canWithdraw(amount)) {
            System.out.println("\n[!] Insufficient funds or violation of account minimum balance/overdraft limits!");
            pause();
            return;
        }

        System.out.print("Enter remark / note (optional): ");
        String note = scanner.nextLine().trim();
        if (note.isEmpty()) {
            note = "ATM / Counter Withdrawal";
        }

        boolean ok = bankService.withdraw(account.getAccountNumber(), amount, note);
        if (ok) {
            System.out.println("\n[✓] Successfully withdrawn " + SecurityUtil.formatCurrency(amount));
            System.out.println("    New Balance: " + SecurityUtil.formatCurrency(account.getBalance()));
        } else {
            System.out.println("\n[!] Withdrawal failed.");
        }
        pause();
    }

    private void performTransfer(Account account) {
        printHeader("TRANSFER MONEY");
        System.out.print("Enter Destination Account Number: ");
        String destAccNo = scanner.nextLine().trim();

        if (destAccNo.equals(account.getAccountNumber())) {
            System.out.println("[!] You cannot transfer money to your own same account.");
            pause();
            return;
        }

        Account destAcc = bankService.getAccount(destAccNo);
        if (destAcc == null) {
            System.out.println("[!] Destination account number not found.");
            pause();
            return;
        }

        System.out.println("Recipient Name: " + destAcc.getAccountHolderName());
        System.out.print("Enter amount to transfer (LKR): ");
        double amount = readDoubleInput();

        if (amount <= 0) {
            System.out.println("[!] Transfer amount must be positive.");
            pause();
            return;
        }

        if (!account.canWithdraw(amount)) {
            System.out.println("\n[!] Insufficient balance to complete this transfer.");
            pause();
            return;
        }

        System.out.print("Enter transfer remarks: ");
        String remarks = scanner.nextLine().trim();

        System.out.print("\nAre you sure you want to transfer " + SecurityUtil.formatCurrency(amount) +
                " to " + destAcc.getAccountHolderName() + " (Acc #" + destAccNo + ")? (Y/N): ");
        String confirm = scanner.nextLine().trim();
        if (!confirm.equalsIgnoreCase("Y")) {
            System.out.println("[!] Transfer cancelled.");
            pause();
            return;
        }

        boolean ok = bankService.transferFunds(account.getAccountNumber(), destAccNo, amount, remarks);
        if (ok) {
            System.out.println("\n[✓] Transfer completed successfully!");
            System.out.println("    Updated Balance: " + SecurityUtil.formatCurrency(account.getBalance()));
        } else {
            System.out.println("\n[!] Transfer failed. Please verify account parameters.");
        }
        pause();
    }

    private void showTransactionHistory(Account account) {
        printHeader("TRANSACTION HISTORY / MINI-STATEMENT");
        List<Transaction> txns = account.getTransactions();
        if (txns.isEmpty()) {
            System.out.println("No transactions found for this account.");
        } else {
            System.out.printf("%-14s | %-19s | %-15s | %14s | %14s | %s%n",
                    "TXN ID", "DATE & TIME", "TYPE", "AMOUNT", "BALANCE AFTER", "DESCRIPTION");
            System.out.println("-".repeat(100));
            for (Transaction t : txns) {
                System.out.printf("%-14s | %-19s | %-15s | %14s | %14s | %s%n",
                        t.getId(),
                        t.getFormattedTimestamp(),
                        t.getType().getLabel(),
                        SecurityUtil.formatCurrency(t.getAmount()),
                        SecurityUtil.formatCurrency(t.getBalanceAfter()),
                        t.getDescription()
                );
            }
        }
        pause();
    }

    private void performChangePin(Account account) {
        printHeader("CHANGE SECURITY PIN");
        System.out.print("Enter current 8-digit PIN: ");
        String oldPin = scanner.nextLine().trim();

        if (!account.validatePin(oldPin)) {
            System.out.println("[!] Current PIN is incorrect.");
            pause();
            return;
        }

        System.out.print("Enter NEW 8-digit PIN: ");
        String newPin = scanner.nextLine().trim();

        if (!SecurityUtil.isValidPinFormat(newPin)) {
            System.out.println("[!] New PIN must be exactly 8 numeric digits.");
            pause();
            return;
        }

        System.out.print("Confirm NEW 8-digit PIN: ");
        String confirmPin = scanner.nextLine().trim();

        if (!newPin.equals(confirmPin)) {
            System.out.println("[!] PIN confirmation did not match.");
            pause();
            return;
        }

        boolean ok = bankService.updatePin(account.getAccountNumber(), oldPin, newPin);
        if (ok) {
            System.out.println("\n[✓] Your PIN has been changed successfully!");
        } else {
            System.out.println("\n[!] Could not update PIN.");
        }
        pause();
    }

    private void handleOpenAccount() {
        printHeader("OPEN NEW BANK ACCOUNT");
        System.out.println("Select Account Type:");
        System.out.println("  1. Savings Account (Earns 5% interest per year, min balance LKR 1,000)");
        System.out.println("  2. Checking / Current Account (Overdraft facility up to LKR 25,000)");
        System.out.print("Choice [1-2]: ");
        String typeChoice = scanner.nextLine().trim();

        if (!typeChoice.equals("1") && !typeChoice.equals("2")) {
            System.out.println("[!] Invalid account type selection.");
            pause();
            return;
        }

        System.out.print("Enter Full Name        : ");
        String name = scanner.nextLine().trim();
        if (name.isEmpty()) {
            System.out.println("[!] Name cannot be empty.");
            pause();
            return;
        }

        System.out.print("Enter Email Address    : ");
        String email = scanner.nextLine().trim();

        System.out.print("Enter Mobile Number    : ");
        String phone = scanner.nextLine().trim();

        System.out.print("Set 8-digit Secret PIN : ");
        String pin = scanner.nextLine().trim();
        if (!SecurityUtil.isValidPinFormat(pin)) {
            System.out.println("[!] PIN must be exactly 8 digits (e.g. 12345678).");
            pause();
            return;
        }

        System.out.print("Enter Initial Deposit (LKR): ");
        double deposit = readDoubleInput();

        Account created;
        if (typeChoice.equals("1")) {
            if (deposit < 1000.0) {
                System.out.println("[!] Minimum opening deposit for Savings is LKR 1,000.00");
                pause();
                return;
            }
            created = bankService.createSavingsAccount(name, email, phone, pin, deposit, 0.05, 1000.0);
        } else {
            if (deposit < 2000.0) {
                System.out.println("[!] Minimum opening deposit for Checking is LKR 2,000.00");
                pause();
                return;
            }
            created = bankService.createCheckingAccount(name, email, phone, pin, deposit, 25000.0);
        }

        System.out.println("\n======================================================");
        System.out.println("  CONGRATULATIONS! ACCOUNT CREATED SUCCESSFULLY");
        System.out.println("======================================================");
        System.out.println("  Account Number : " + created.getAccountNumber());
        System.out.println("  Account Holder : " + created.getAccountHolderName());
        System.out.println("  Account Type   : " + created.getAccountType().getDisplayName());
        System.out.println("  Opening Balance: " + SecurityUtil.formatCurrency(created.getBalance()));
        System.out.println("  Secret PIN     : " + pin + " (Please keep this confidential!)");
        System.out.println("======================================================");
        pause();
    }

    private void handleAdminOverview() {
        printHeader("BANK MANAGER / ADMIN DASHBOARD");
        Collection<Account> all = bankService.getAllAccounts();
        System.out.println("Total Registered Accounts : " + all.size());
        System.out.println("Total Bank Capital/Holdings: " + SecurityUtil.formatCurrency(bankService.getTotalBankReserves()));
        System.out.println("------------------------------------------------------------------------------------------------");
        System.out.printf("%-10s | %-20s | %-12s | %15s | %s%n", "ACC NO", "HOLDER NAME", "TYPE", "BALANCE", "EMAIL");
        System.out.println("------------------------------------------------------------------------------------------------");
        for (Account a : all) {
            System.out.printf("%-10s | %-20s | %-12s | %15s | %s%n",
                    a.getAccountNumber(),
                    a.getAccountHolderName(),
                    a.getAccountType().name(),
                    SecurityUtil.formatCurrency(a.getBalance()),
                    a.getEmail());
        }
        System.out.println("------------------------------------------------------------------------------------------------");
        System.out.print("\nAdmin Action: Apply monthly interest to all Savings accounts now? (Y/N): ");
        String ans = scanner.nextLine().trim();
        if (ans.equalsIgnoreCase("Y")) {
            int applied = bankService.applyMonthlyInterestToAllSavings();
            System.out.println("[✓] Monthly interest credited successfully to " + applied + " savings accounts!");
        }
        pause();
    }

    private void printHeader(String title) {
        System.out.println("\n======================================================");
        System.out.println("  " + title);
        System.out.println("======================================================");
    }

    private double readDoubleInput() {
        try {
            String line = scanner.nextLine().trim();
            return Double.parseDouble(line);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void pause() {
        System.out.print("\nPress [Enter] to continue...");
        scanner.nextLine();
    }
}
