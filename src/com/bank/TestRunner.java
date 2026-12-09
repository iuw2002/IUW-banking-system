package com.bank;

import com.bank.model.*;
import com.bank.service.BankService;
import com.bank.service.OtpService;
import com.bank.service.StorageService;

import java.io.File;

/**
 * Automated Test Suite to verify all banking operations and persistence.
 */
public class TestRunner {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("    RUNNING IUW BANKING AUTOMATED TEST SUITE      ");
        System.out.println("==================================================");

        String testDb = "data/test_bank_data.txt";
        new File(testDb).delete();

        StorageService storage = new StorageService(testDb);
        BankService bank = new BankService(storage);

        int passed = 0;
        int failed = 0;

        // Test 1: Check demo accounts created
        if (bank.getAllAccounts().size() == 2) {
            System.out.println("[PASS] Demo accounts successfully initialized.");
            passed++;
        } else {
            System.err.println("[FAIL] Demo accounts count incorrect: " + bank.getAllAccounts().size());
            failed++;
        }

        // Test 2: Authentication
        Account induru = bank.authenticate("1001001", "12345678");
        if (induru != null && induru.getAccountHolderName().equals("S.W.M. Induru Udakara Wanninayaka")) {
            System.out.println("[PASS] Authentication with valid credentials succeeded.");
            passed++;
        } else {
            System.err.println("[FAIL] Authentication failed.");
            failed++;
        }

        Account invalidAuth = bank.authenticate("1001001", "99999999");
        if (invalidAuth == null) {
            System.out.println("[PASS] Authentication correctly rejected invalid PIN.");
            passed++;
        } else {
            System.err.println("[FAIL] Authentication accepted invalid PIN!");
            failed++;
        }

        // Test 3: Deposit
        double prevBalance = induru.getBalance();
        boolean depOk = bank.deposit("1001001", 5000.0, "ATM Cash Deposit");
        if (depOk && induru.getBalance() == prevBalance + 5000.0) {
            System.out.println("[PASS] Deposit functionality verified (New Balance: " + induru.getBalance() + ").");
            passed++;
        } else {
            System.err.println("[FAIL] Deposit failed.");
            failed++;
        }

        // Test 4: Withdrawal with Savings minimum balance validation
        // Savings min balance 1000
        double currentBal = induru.getBalance();
        boolean overWithdraw = bank.withdraw("1001001", currentBal - 500, "Should Fail");
        if (!overWithdraw) {
            System.out.println("[PASS] Savings account minimum balance restriction correctly enforced.");
            passed++;
        } else {
            System.err.println("[FAIL] Savings account allowed withdrawing below minimum balance!");
            failed++;
        }

        boolean validWithdraw = bank.withdraw("1001001", 2000.0, "Grocery Expense");
        if (validWithdraw && induru.getBalance() == currentBal - 2000.0) {
            System.out.println("[PASS] Valid withdrawal processed successfully.");
            passed++;
        } else {
            System.err.println("[FAIL] Valid withdrawal failed.");
            failed++;
        }

        // Test 5: Checking Account Overdraft
        Account checkingAcc = bank.getAccount("1001002");
        double checkingBal = checkingAcc.getBalance();
        boolean overDraftOk = bank.withdraw("1001002", checkingBal + 10000.0, "Business Equipment");
        if (overDraftOk && checkingAcc.getBalance() == -10000.0) {
            System.out.println("[PASS] Checking account overdraft feature verified (Balance: " + checkingAcc.getBalance() + ").");
            passed++;
        } else {
            System.err.println("[FAIL] Overdraft withdrawal failed.");
            failed++;
        }

        // Test 6: Fund Transfer between accounts
        double induruBefore = induru.getBalance();
        double checkingBefore = bank.getAccount("1001002").getBalance();
        boolean transferOk = bank.transferFunds("1001001", "1001002", 3000.0, "Personal Transfer");
        if (transferOk && induru.getBalance() == induruBefore - 3000.0 && bank.getAccount("1001002").getBalance() == checkingBefore + 3000.0) {
            System.out.println("[PASS] Inter-account fund transfer verified.");
            passed++;
        } else {
            System.err.println("[FAIL] Fund transfer failed.");
            failed++;
        }

        // Test 7: Persistence Verification
        StorageService storage2 = new StorageService(testDb);
        BankService bank2 = new BankService(storage2);
        Account reloadedInduru = bank2.getAccount("1001001");
        if (reloadedInduru != null && Math.abs(reloadedInduru.getBalance() - induru.getBalance()) < 0.001) {
            System.out.println("[PASS] Data persistence verified across application reload.");
            passed++;
        } else {
            System.err.println("[FAIL] Data persistence reload failed.");
            failed++;
        }

        // Test 8: Salted PBKDF2-HMAC-SHA256 Hashing Verification
        if (reloadedInduru != null && reloadedInduru.getPinHash().startsWith("PBKDF2$")) {
            System.out.println("[PASS] Salted PBKDF2-HMAC-SHA256 PIN encryption verified.");
            passed++;
        } else {
            System.err.println("[FAIL] PIN hash is not using PBKDF2!");
            failed++;
        }

        // Test 9: Brute-Force Account Lockout Protection (3 failed attempts)
        bank2.authenticate("1001001", "00000001");
        bank2.authenticate("1001001", "00000002");
        bank2.authenticate("1001001", "00000003");
        Account blockedDuringLock = bank2.authenticate("1001001", "12345678");
        if (bank2.isAccountLocked("1001001") && blockedDuringLock == null) {
            System.out.println("[PASS] Brute-force protection locked account after 3 failed PIN attempts.");
            passed++;
        } else {
            System.err.println("[FAIL] Brute-force lockout protection failed!");
            failed++;
        }

        // Test 10: Phone & Email OTP Verification Flow
        String testOtpLog = "data/test_otp_inbox.log";
        OtpService otpService = new OtpService(testOtpLog);
        OtpService.OtpChallenge phoneCh = otpService.createChallenge("LOGIN", "1001001", "PHONE", "0771234567");
        OtpService.VerifyStatus wrongOtp = otpService.verifyChallenge(phoneCh.challengeId, "1001001", "000000");
        OtpService.VerifyStatus rightOtp = otpService.verifyChallenge(phoneCh.challengeId, "1001001", phoneCh.rawCode);
        OtpService.VerifyStatus replayOtp = otpService.verifyChallenge(phoneCh.challengeId, "1001001", phoneCh.rawCode);
        if (phoneCh.rawCode.matches("\\d{6}")
                && wrongOtp == OtpService.VerifyStatus.INVALID
                && rightOtp == OtpService.VerifyStatus.VALID
                && replayOtp == OtpService.VerifyStatus.NOT_FOUND) {
            System.out.println("[PASS] 6-digit Phone/Email OTP generation, validation & single-use protection verified.");
            passed++;
        } else {
            System.err.println("[FAIL] OTP verification logic failed!");
            failed++;
        }
        new File(testOtpLog).delete();

        // Clean up test file
        new File(testDb).delete();

        System.out.println("==================================================");
        System.out.println("  SUMMARY: " + passed + " PASSED, " + failed + " FAILED");
        System.out.println("==================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
