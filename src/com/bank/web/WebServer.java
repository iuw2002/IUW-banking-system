package com.bank.web;

import com.bank.model.*;
import com.bank.service.BankService;
import com.bank.service.OtpService;
import com.bank.service.SecurityUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Built-in lightweight Web Server and REST API for IUW Banking.
 * Features session token authentication, brute-force protection, PIN-verified
 * transactions, admin passcode protection, and security headers.
 */
public class WebServer {
    private static final long SESSION_TTL_MS = 15 * 60 * 1000L; // 15 minutes
    private static final long LOGIN_TICKET_TTL_MS = 3 * 60 * 1000L; // 3 minutes for 2FA step
    private static final String ADMIN_PASSCODE = "IUW@2026";

    private final BankService bankService;
    private final OtpService otpService = new OtpService("data/otp_inbox.log");
    private final int port;
    private final File webRoot;
    private final Map<String, SessionInfo> activeSessions = new ConcurrentHashMap<>();
    private final Map<String, SessionInfo> pendingLoginTickets = new ConcurrentHashMap<>();
    private HttpServer server;

    private static class SessionInfo {
        final String accountNumber;
        volatile long expiresAtMillis;

        SessionInfo(String accountNumber, long expiresAtMillis) {
            this.accountNumber = accountNumber;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    public WebServer(BankService bankService, int port, String webDir) {
        this.bankService = bankService;
        this.port = port;
        this.webRoot = new File(webDir);
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/", new StaticFileHandler(webRoot));

        // REST API routes
        server.createContext("/api/auth/login", new LoginHandler());
        server.createContext("/api/auth/verify-otp", new VerifyLoginOtpHandler());
        server.createContext("/api/auth/resend-otp", new ResendLoginOtpHandler());
        server.createContext("/api/auth/register-otp", new RegisterOtpHandler());
        server.createContext("/api/auth/register", new RegisterHandler());
        server.createContext("/api/auth/logout", new LogoutHandler());
        server.createContext("/api/account/details", new AccountDetailsHandler());
        server.createContext("/api/account/lookup", new AccountLookupHandler());
        server.createContext("/api/account/update-profile", new UpdateProfileHandler());
        server.createContext("/api/account/change-pin", new ChangePinHandler());
        server.createContext("/api/transactions/deposit", new DepositHandler());
        server.createContext("/api/transactions/withdraw", new WithdrawHandler());
        server.createContext("/api/transactions/transfer", new TransferHandler());
        server.createContext("/api/transactions/history", new TransactionHistoryHandler());
        server.createContext("/api/reports/statement", new StatementReportHandler());
        server.createContext("/api/admin/overview", new AdminOverviewHandler());
        server.createContext("/api/admin/apply-interest", new ApplyInterestHandler());

        server.setExecutor(null);
        server.start();
        System.out.println("============================================================");
        System.out.println("  IUW BANKING - WEB APPLICATION RUNNING");
        System.out.println("  URL: http://localhost:" + port);
        System.out.println("============================================================");
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    public int getPort() {
        return port;
    }

    private String createSession(String accountNumber) {
        String token = SecurityUtil.generateSessionToken();
        activeSessions.put(token, new SessionInfo(accountNumber, System.currentTimeMillis() + SESSION_TTL_MS));
        return token;
    }

    private String extractToken(HttpExchange exchange) {
        String auth = exchange.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String custom = exchange.getRequestHeaders().getFirst("X-Auth-Token");
        return custom != null ? custom.trim() : null;
    }

    /**
     * Validates bearer token and confirms it belongs to expectedAccNo (if non-null).
     * Sends 401 automatically if invalid/expired.
     */
    private String requireAuthenticatedAccount(HttpExchange exchange, String expectedAccNo) throws IOException {
        String token = extractToken(exchange);
        if (token == null || token.isEmpty()) {
            sendJsonResponse(exchange, 401, "{\"success\":false,\"sessionExpired\":true,\"message\":\"Authentication required. Please sign in.\"}");
            return null;
        }
        SessionInfo session = activeSessions.get(token);
        if (session == null || System.currentTimeMillis() > session.expiresAtMillis) {
            activeSessions.remove(token);
            sendJsonResponse(exchange, 401, "{\"success\":false,\"sessionExpired\":true,\"message\":\"Session expired. Please sign in again.\"}");
            return null;
        }
        if (expectedAccNo != null && !expectedAccNo.trim().isEmpty() && !session.accountNumber.equals(expectedAccNo.trim())) {
            sendJsonResponse(exchange, 403, "{\"success\":false,\"message\":\"Access denied for this account.\"}");
            return null;
        }
        // Sliding expiration refresh
        session.expiresAtMillis = System.currentTimeMillis() + SESSION_TTL_MS;
        return session.accountNumber;
    }

    private boolean requireAdminAuth(HttpExchange exchange) throws IOException {
        String passcode = exchange.getRequestHeaders().getFirst("X-Admin-Passcode");
        if (passcode == null || !ADMIN_PASSCODE.equals(passcode.trim())) {
            sendJsonResponse(exchange, 403, "{\"success\":false,\"message\":\"Invalid Admin Security Passcode.\"}");
            return false;
        }
        return true;
    }

    private boolean handlePreflightIfOptions(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            applySecurityAndCorsHeaders(exchange);
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private void applySecurityAndCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Auth-Token, X-Admin-Passcode");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
    }

    // -------------------------------------------------------------
    // HTTP HANDLERS
    // -------------------------------------------------------------

    private class StaticFileHandler implements HttpHandler {
        private final File baseDir;

        public StaticFileHandler(File baseDir) {
            this.baseDir = baseDir;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }

            File baseCanonical = baseDir.getCanonicalFile();
            File file = new File(baseCanonical, path.replace('/', File.separatorChar)).getCanonicalFile();
            if (!file.getPath().startsWith(baseCanonical.getPath()) || !file.exists() || file.isDirectory()) {
                file = new File(baseCanonical, "index.html");
                if (!file.exists()) {
                    sendResponse(exchange, 404, "text/plain", "File not found: " + path);
                    return;
                }
            }

            String mimeType = getMimeType(file.getName());
            byte[] bytes = Files.readAllBytes(file.toPath());
            applySecurityAndCorsHeaders(exchange);
            exchange.getResponseHeaders().set("Content-Type", mimeType);
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String accNo = body.get("accountNumber");
            String pin = body.get("pin");
            String requestedChannel = body.getOrDefault("channel", "PHONE");

            if (bankService.isAccountLocked(accNo)) {
                long secs = bankService.getRemainingLockSeconds(accNo);
                sendJsonResponse(exchange, 423, "{\"success\":false,\"locked\":true,\"lockedSeconds\":" + secs
                        + ",\"message\":\"Account temporarily locked due to multiple failed PIN attempts. Try again in " + secs + "s.\"}");
                return;
            }

            Account account = bankService.authenticate(accNo, pin);
            if (account == null) {
                if (bankService.isAccountLocked(accNo)) {
                    long secs = bankService.getRemainingLockSeconds(accNo);
                    sendJsonResponse(exchange, 423, "{\"success\":false,\"locked\":true,\"lockedSeconds\":" + secs
                            + ",\"message\":\"3 failed PIN attempts detected. Account locked for " + secs + " seconds.\"}");
                    return;
                }
                int remaining = bankService.getRemainingAttempts(accNo);
                String msg = bankService.getAccount(accNo) != null
                        ? "Invalid PIN. " + remaining + " attempt(s) remaining before temporary lock."
                        : "Invalid Account Number or PIN.";
                sendJsonResponse(exchange, 401, "{\"success\":false,\"remainingAttempts\":" + remaining + ",\"message\":\"" + msg + "\"}");
                return;
            }

            String phone = account.getPhoneNumber();
            String email = account.getEmail();
            String channel = "EMAIL".equalsIgnoreCase(requestedChannel) ? "EMAIL" : "PHONE";
            if ("PHONE".equals(channel) && (phone == null || phone.trim().isEmpty())) {
                channel = "EMAIL";
            } else if ("EMAIL".equals(channel) && (email == null || email.trim().isEmpty())) {
                channel = "PHONE";
            }
            String rawDestination = "EMAIL".equals(channel) ? email : phone;

            String loginTicket = SecurityUtil.generateSessionToken();
            pendingLoginTickets.put(loginTicket, new SessionInfo(account.getAccountNumber(), System.currentTimeMillis() + LOGIN_TICKET_TTL_MS));
            OtpService.OtpChallenge ch = otpService.createChallenge("LOGIN", account.getAccountNumber(), channel, rawDestination);

            String json = String.format(Locale.US,
                    "{\"success\":true,\"otpRequired\":true,\"loginTicket\":\"%s\",\"challengeId\":\"%s\",\"channel\":\"%s\",\"maskedDestination\":\"%s\",\"maskedPhone\":\"%s\",\"maskedEmail\":\"%s\",\"hasPhone\":%b,\"hasEmail\":%b,\"expiresInSeconds\":%d,\"deliveryPreview\":\"%s\",\"holderName\":\"%s\"}",
                    loginTicket,
                    ch.challengeId,
                    ch.channel,
                    escapeJson(ch.maskedDestination),
                    escapeJson(OtpService.maskDestination("PHONE", phone)),
                    escapeJson(OtpService.maskDestination("EMAIL", email)),
                    phone != null && !phone.trim().isEmpty(),
                    email != null && !email.trim().isEmpty(),
                    OtpService.OTP_TTL_MS / 1000,
                    ch.rawCode,
                    escapeJson(account.getAccountHolderName())
            );
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class ResendLoginOtpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String loginTicket = body.get("loginTicket");
            String requestedChannel = body.getOrDefault("channel", "PHONE");

            SessionInfo ticketInfo = loginTicket == null ? null : pendingLoginTickets.get(loginTicket);
            if (ticketInfo == null || System.currentTimeMillis() > ticketInfo.expiresAtMillis) {
                if (loginTicket != null) pendingLoginTickets.remove(loginTicket);
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"Login verification session expired. Please sign in again.\"}");
                return;
            }

            Account account = bankService.getAccount(ticketInfo.accountNumber);
            if (account == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found.\"}");
                return;
            }

            String channel = "EMAIL".equalsIgnoreCase(requestedChannel) ? "EMAIL" : "PHONE";
            String rawDest = "EMAIL".equals(channel) ? account.getEmail() : account.getPhoneNumber();
            if (rawDest == null || rawDest.trim().isEmpty()) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"No " + channel.toLowerCase() + " registered on this account.\"}");
                return;
            }

            ticketInfo.expiresAtMillis = System.currentTimeMillis() + LOGIN_TICKET_TTL_MS;
            OtpService.OtpChallenge ch = otpService.createChallenge("LOGIN", account.getAccountNumber(), channel, rawDest);
            String json = String.format(Locale.US,
                    "{\"success\":true,\"challengeId\":\"%s\",\"channel\":\"%s\",\"maskedDestination\":\"%s\",\"expiresInSeconds\":%d,\"deliveryPreview\":\"%s\"}",
                    ch.challengeId, ch.channel, escapeJson(ch.maskedDestination), OtpService.OTP_TTL_MS / 1000, ch.rawCode);
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class VerifyLoginOtpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String loginTicket = body.get("loginTicket");
            String challengeId = body.get("challengeId");
            String otp = body.get("otp");

            SessionInfo ticketInfo = loginTicket == null ? null : pendingLoginTickets.get(loginTicket);
            if (ticketInfo == null || System.currentTimeMillis() > ticketInfo.expiresAtMillis) {
                if (loginTicket != null) pendingLoginTickets.remove(loginTicket);
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"Verification ticket expired. Please sign in again.\"}");
                return;
            }

            OtpService.VerifyStatus status = otpService.verifyChallenge(challengeId, ticketInfo.accountNumber, otp);
            if (status != OtpService.VerifyStatus.VALID) {
                String msg;
                if (status == OtpService.VerifyStatus.EXPIRED) {
                    msg = "Verification code expired. Please request a new code.";
                } else if (status == OtpService.VerifyStatus.TOO_MANY_ATTEMPTS) {
                    pendingLoginTickets.remove(loginTicket);
                    msg = "Too many invalid OTP attempts. Please sign in again.";
                } else {
                    OtpService.OtpChallenge remainingCh = otpService.getChallenge(challengeId);
                    int left = remainingCh != null ? remainingCh.attemptsLeft : 0;
                    msg = "Invalid verification code." + (left > 0 ? " " + left + " attempt(s) remaining." : "");
                }
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"" + msg + "\"}");
                return;
            }

            pendingLoginTickets.remove(loginTicket);
            Account account = bankService.getAccount(ticketInfo.accountNumber);
            if (account == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found.\"}");
                return;
            }

            String token = createSession(account.getAccountNumber());
            String json = "{\"success\":true,\"token\":\"" + token + "\",\"expiresInSeconds\":" + (SESSION_TTL_MS / 1000)
                    + ",\"account\":" + accountToJson(account) + "}";
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class RegisterOtpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String channel = "EMAIL".equalsIgnoreCase(body.get("channel")) ? "EMAIL" : "PHONE";
            String phone = body.getOrDefault("phone", "").trim();
            String email = body.getOrDefault("email", "").trim();
            String rawDest = "EMAIL".equals(channel) ? email : phone;

            if (rawDest.isEmpty()) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Please enter your " + ("EMAIL".equals(channel) ? "Email Address" : "Mobile Phone Number") + " first.\"}");
                return;
            }

            OtpService.OtpChallenge ch = otpService.createChallenge("REGISTER", rawDest, channel, rawDest);
            String json = String.format(Locale.US,
                    "{\"success\":true,\"challengeId\":\"%s\",\"channel\":\"%s\",\"maskedDestination\":\"%s\",\"expiresInSeconds\":%d,\"deliveryPreview\":\"%s\"}",
                    ch.challengeId, ch.channel, escapeJson(ch.maskedDestination), OtpService.OTP_TTL_MS / 1000, ch.rawCode);
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class LogoutHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            String token = extractToken(exchange);
            if (token != null) {
                activeSessions.remove(token);
            }
            sendJsonResponse(exchange, 200, "{\"success\":true,\"message\":\"Logged out securely.\"}");
        }
    }

    private class RegisterHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String name = body.get("name");
            String nic = body.get("nic");
            String email = body.get("email");
            String phone = body.get("phone");
            String address = body.get("address");
            String dob = body.get("dob");
            String branch = body.get("branch");
            String type = body.get("type");
            String pin = body.get("pin");
            String challengeId = body.get("challengeId");
            String otp = body.get("otp");
            String otpChannel = body.getOrDefault("otpChannel", "PHONE");
            double deposit = parseDouble(body.get("deposit"), 0);

            if (name == null || name.trim().isEmpty() || !SecurityUtil.isValidPinFormat(pin)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Full Name is required and PIN must be 8 numeric digits.\"}");
                return;
            }

            String expectedContact = "EMAIL".equalsIgnoreCase(otpChannel)
                    ? (email != null ? email.trim() : "")
                    : (phone != null ? phone.trim() : "");
            OtpService.VerifyStatus otpStatus = otpService.verifyChallenge(challengeId, expectedContact, otp);
            if (otpStatus != OtpService.VerifyStatus.VALID) {
                String msg = otpStatus == OtpService.VerifyStatus.EXPIRED
                        ? "Verification code expired. Please request a new code."
                        : "Please verify your Phone or Email with a valid 6-digit OTP code.";
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"" + msg + "\"}");
                return;
            }

            try {
                Account acc;
                if ("CHECKING".equalsIgnoreCase(type)) {
                    if (deposit < 2000) {
                        sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Minimum deposit for Checking account is LKR 2,000.\"}");
                        return;
                    }
                    acc = bankService.createCheckingAccount(name, nic, email, phone, address, dob, branch, pin, deposit, 25000.0);
                } else {
                    if (deposit < 1000) {
                        sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Minimum deposit for Savings account is LKR 1,000.\"}");
                        return;
                    }
                    acc = bankService.createSavingsAccount(name, nic, email, phone, address, dob, branch, pin, deposit, 0.05, 1000.0);
                }

                String token = createSession(acc.getAccountNumber());
                String json = "{\"success\":true,\"message\":\"Account created successfully!\",\"token\":\"" + token
                        + "\",\"account\":" + accountToJson(acc) + "}";
                sendJsonResponse(exchange, 201, json);
            } catch (Exception e) {
                sendJsonResponse(exchange, 500, "{\"success\":false,\"message\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    private class AccountDetailsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            Map<String, String> params = parseQueryParams(exchange.getRequestURI().getQuery());
            String accNo = params.get("acc");
            String authAcc = requireAuthenticatedAccount(exchange, accNo);
            if (authAcc == null) return;

            Account acc = bankService.getAccount(authAcc);
            if (acc == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found\"}");
                return;
            }
            sendJsonResponse(exchange, 200, "{\"success\":true,\"account\":" + accountToJson(acc) + "}");
        }
    }

    private class AccountLookupHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (requireAuthenticatedAccount(exchange, null) == null) return;

            Map<String, String> params = parseQueryParams(exchange.getRequestURI().getQuery());
            String accNo = params.get("acc");
            Account acc = bankService.getAccount(accNo);
            if (acc == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Beneficiary account not found\"}");
                return;
            }
            sendJsonResponse(exchange, 200, String.format("{\"success\":true,\"accountNumber\":\"%s\",\"holderName\":\"%s\",\"type\":\"%s\",\"branch\":\"%s\"}",
                    acc.getAccountNumber(), escapeJson(acc.getAccountHolderName()), acc.getAccountType().name(), escapeJson(acc.getBranch())));
        }
    }

    private class UpdateProfileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String accNo = body.get("accountNumber");
            if (requireAuthenticatedAccount(exchange, accNo) == null) return;

            String email = body.get("email");
            String phone = body.get("phone");
            String address = body.get("address");

            boolean ok = bankService.updateProfile(accNo, email, phone, address);
            if (ok) {
                Account acc = bankService.getAccount(accNo);
                sendJsonResponse(exchange, 200, "{\"success\":true,\"message\":\"Profile updated successfully!\",\"account\":" + accountToJson(acc) + "}");
            } else {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Could not update profile.\"}");
            }
        }
    }

    private class DepositHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String accNo = body.get("accountNumber");
            if (requireAuthenticatedAccount(exchange, accNo) == null) return;

            double amount = parseDouble(body.get("amount"), 0);
            String note = body.getOrDefault("description", "Cash Deposit");
            String depositor = body.getOrDefault("depositorName", "");
            String method = body.getOrDefault("paymentMethod", "Cash");

            if (amount <= 0) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Deposit amount must be greater than zero.\"}");
                return;
            }

            String fullDesc = note + " via " + method;
            if (!depositor.isEmpty()) {
                fullDesc += " (Depositor: " + depositor + ")";
            }

            boolean ok = bankService.deposit(accNo, amount, fullDesc);
            if (!ok) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Deposit failed. Account not found.\"}");
                return;
            }

            Account acc = bankService.getAccount(accNo);
            Transaction latest = acc.getTransactions().get(acc.getTransactions().size() - 1);
            String json = String.format(Locale.US, "{\"success\":true,\"message\":\"Deposit successful!\",\"balance\":%.2f,\"receipt\":%s}",
                    acc.getBalance(), transactionToJson(latest, acc.getAccountHolderName(), accNo));
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class WithdrawHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String accNo = body.get("accountNumber");
            if (requireAuthenticatedAccount(exchange, accNo) == null) return;

            String pin = body.get("pin");
            double amount = parseDouble(body.get("amount"), 0);
            String note = body.getOrDefault("description", "ATM Withdrawal");
            String channel = body.getOrDefault("channel", "Online / Counter");

            if (amount <= 0) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Withdrawal amount must be greater than zero.\"}");
                return;
            }

            Account acc = bankService.getAccount(accNo);
            if (acc == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found.\"}");
                return;
            }
            if (pin == null || !acc.validatePin(pin.trim())) {
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"Invalid 8-digit Transaction PIN. Withdrawal declined.\"}");
                return;
            }
            if (!acc.canWithdraw(amount)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Insufficient funds or account limits violated.\"}");
                return;
            }

            String fullDesc = note + " (" + channel + ")";
            boolean ok = bankService.withdraw(accNo, amount, fullDesc);
            if (!ok) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Withdrawal failed.\"}");
                return;
            }

            Transaction latest = acc.getTransactions().get(acc.getTransactions().size() - 1);
            String json = String.format(Locale.US, "{\"success\":true,\"message\":\"Withdrawal successful!\",\"balance\":%.2f,\"receipt\":%s}",
                    acc.getBalance(), transactionToJson(latest, acc.getAccountHolderName(), accNo));
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class TransferHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String fromAcc = body.get("fromAccount");
            if (requireAuthenticatedAccount(exchange, fromAcc) == null) return;

            String toAcc = body.get("toAccount");
            String pin = body.get("pin");
            double amount = parseDouble(body.get("amount"), 0);
            String remarks = body.getOrDefault("remarks", "");
            String category = body.getOrDefault("category", "General");

            if (fromAcc == null || toAcc == null || fromAcc.equals(toAcc)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Invalid sender or recipient account.\"}");
                return;
            }
            if (amount <= 0) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Transfer amount must be greater than zero.\"}");
                return;
            }

            Account sender = bankService.getAccount(fromAcc);
            Account recipient = bankService.getAccount(toAcc);

            if (sender == null || recipient == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found. Verify account numbers.\"}");
                return;
            }
            if (pin == null || !sender.validatePin(pin.trim())) {
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"Invalid 8-digit Transaction PIN. Transfer declined.\"}");
                return;
            }
            if (!sender.canWithdraw(amount)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Insufficient funds to complete transfer.\"}");
                return;
            }

            String note = remarks.isEmpty() ? category : (category + " - " + remarks);
            boolean ok = bankService.transferFunds(fromAcc, toAcc, amount, note);
            if (!ok) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Transfer failed.\"}");
                return;
            }

            Transaction latest = sender.getTransactions().get(sender.getTransactions().size() - 1);
            String receipt = String.format(Locale.US, "{\"txnId\":\"%s\",\"type\":\"TRANSFER_OUT\",\"amount\":%.2f,\"balanceAfter\":%.2f,\"timestamp\":\"%s\",\"description\":\"%s\",\"senderAcc\":\"%s\",\"senderName\":\"%s\",\"recipientAcc\":\"%s\",\"recipientName\":\"%s\"}",
                    latest.getId(), latest.getAmount(), latest.getBalanceAfter(), latest.getFormattedTimestamp(),
                    escapeJson(latest.getDescription()), fromAcc, escapeJson(sender.getAccountHolderName()),
                    toAcc, escapeJson(recipient.getAccountHolderName()));

            String json = String.format(Locale.US, "{\"success\":true,\"message\":\"Transfer completed successfully!\",\"balance\":%.2f,\"receipt\":%s}",
                    sender.getBalance(), receipt);
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class TransactionHistoryHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            Map<String, String> params = parseQueryParams(exchange.getRequestURI().getQuery());
            String accNo = params.get("acc");
            String authAcc = requireAuthenticatedAccount(exchange, accNo);
            if (authAcc == null) return;

            Account acc = bankService.getAccount(authAcc);
            if (acc == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found\"}");
                return;
            }

            StringBuilder sb = new StringBuilder();
            sb.append("{\"success\":true,\"transactions\":[");
            List<Transaction> txns = acc.getTransactions();
            for (int i = txns.size() - 1; i >= 0; i--) {
                sb.append(transactionToJson(txns.get(i), acc.getAccountHolderName(), authAcc));
                if (i > 0) sb.append(",");
            }
            sb.append("]}");
            sendJsonResponse(exchange, 200, sb.toString());
        }
    }

    private class StatementReportHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            Map<String, String> params = parseQueryParams(exchange.getRequestURI().getQuery());
            String accNo = params.get("acc");
            String authAcc = requireAuthenticatedAccount(exchange, accNo);
            if (authAcc == null) return;

            Account acc = bankService.getAccount(authAcc);
            if (acc == null) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"Account not found\"}");
                return;
            }

            double totalDeposits = 0;
            double totalWithdrawals = 0;
            int depositCount = 0;
            int withdrawalCount = 0;

            List<Transaction> txns = acc.getTransactions();
            for (Transaction t : txns) {
                if (t.getType() == TransactionType.DEPOSIT || t.getType() == TransactionType.TRANSFER_IN || t.getType() == TransactionType.INTEREST) {
                    totalDeposits += t.getAmount();
                    depositCount++;
                } else {
                    totalWithdrawals += t.getAmount();
                    withdrawalCount++;
                }
            }

            double netCashFlow = totalDeposits - totalWithdrawals;

            StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("\"success\":true,");
            sb.append("\"reportDate\":\"").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\",");
            sb.append("\"account\":").append(accountToJson(acc)).append(",");
            sb.append("\"summary\":{");
            sb.append(String.format(Locale.US, "\"currentBalance\":%.2f,", acc.getBalance()));
            sb.append(String.format(Locale.US, "\"totalCredits\":%.2f,", totalDeposits));
            sb.append(String.format(Locale.US, "\"totalDebits\":%.2f,", totalWithdrawals));
            sb.append(String.format(Locale.US, "\"netCashFlow\":%.2f,", netCashFlow));
            sb.append("\"creditCount\":").append(depositCount).append(",");
            sb.append("\"debitCount\":").append(withdrawalCount).append(",");
            sb.append("\"totalTransactions\":").append(txns.size());
            sb.append("},");
            sb.append("\"transactions\":[");
            for (int i = txns.size() - 1; i >= 0; i--) {
                sb.append(transactionToJson(txns.get(i), acc.getAccountHolderName(), authAcc));
                if (i > 0) sb.append(",");
            }
            sb.append("]");
            sb.append("}");

            sendJsonResponse(exchange, 200, sb.toString());
        }
    }

    private class ChangePinHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            Map<String, String> body = parseJsonBody(exchange);
            String accNo = body.get("accountNumber");
            if (requireAuthenticatedAccount(exchange, accNo) == null) return;

            String oldPin = body.get("oldPin");
            String newPin = body.get("newPin");

            if (!SecurityUtil.isValidPinFormat(newPin)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"New PIN must be exactly 8 numeric digits.\"}");
                return;
            }
            if (newPin.equals(oldPin)) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"New PIN must be different from your current PIN.\"}");
                return;
            }

            boolean ok = bankService.updatePin(accNo, oldPin, newPin);
            if (ok) {
                sendJsonResponse(exchange, 200, "{\"success\":true,\"message\":\"PIN changed successfully and re-encrypted with PBKDF2-HMAC-SHA256!\"}");
            } else {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Current PIN is incorrect or account not found.\"}");
            }
        }
    }

    private class AdminOverviewHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!requireAdminAuth(exchange)) return;

            Collection<Account> accounts = bankService.getAllAccounts();
            StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("\"success\":true,");
            sb.append(String.format(Locale.US, "\"totalReserves\":%.2f,", bankService.getTotalBankReserves()));
            sb.append("\"accountCount\":").append(accounts.size()).append(",");
            sb.append("\"accounts\":[");
            int i = 0;
            for (Account a : accounts) {
                sb.append(accountToJson(a));
                if (++i < accounts.size()) sb.append(",");
            }
            sb.append("]}");
            sendJsonResponse(exchange, 200, sb.toString());
        }
    }

    private class ApplyInterestHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handlePreflightIfOptions(exchange)) return;
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "application/json", "{\"error\":\"Method Not Allowed\"}");
                return;
            }
            if (!requireAdminAuth(exchange)) return;

            int count = bankService.applyMonthlyInterestToAllSavings();
            sendJsonResponse(exchange, 200, "{\"success\":true,\"message\":\"Monthly interest credited to " + count + " savings accounts.\"}");
        }
    }

    // -------------------------------------------------------------
    // JSON & HELPER METHODS
    // -------------------------------------------------------------

    private String accountToJson(Account a) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"accountNumber\":\"").append(escapeJson(a.getAccountNumber())).append("\",");
        sb.append("\"holderName\":\"").append(escapeJson(a.getAccountHolderName())).append("\",");
        sb.append("\"nic\":\"").append(escapeJson(a.getNic())).append("\",");
        sb.append("\"email\":\"").append(escapeJson(a.getEmail())).append("\",");
        sb.append("\"phone\":\"").append(escapeJson(a.getPhoneNumber())).append("\",");
        sb.append("\"address\":\"").append(escapeJson(a.getAddress())).append("\",");
        sb.append("\"dob\":\"").append(escapeJson(a.getDob())).append("\",");
        sb.append("\"branch\":\"").append(escapeJson(a.getBranch())).append("\",");
        sb.append("\"type\":\"").append(a.getAccountType().name()).append("\",");
        sb.append("\"typeDisplay\":\"").append(escapeJson(a.getAccountType().getDisplayName())).append("\",");
        sb.append("\"encryption\":\"").append(SecurityUtil.isLegacyHash(a.getPinHash()) ? "SHA-256" : "PBKDF2-HMAC-SHA256").append("\",");
        sb.append(String.format(Locale.US, "\"balance\":%.2f,", a.getBalance()));
        sb.append(String.format(Locale.US, "\"formattedBalance\":\"%s\",", escapeJson(SecurityUtil.formatCurrency(a.getBalance()))));
        sb.append("\"createdAt\":\"").append(a.getCreatedAt().toString()).append("\"");

        if (a instanceof SavingsAccount) {
            SavingsAccount sa = (SavingsAccount) a;
            sb.append(String.format(Locale.US, ",\"interestRate\":%.4f", sa.getAnnualInterestRate()));
            sb.append(String.format(Locale.US, ",\"minBalance\":%.2f", sa.getMinimumBalance()));
        } else if (a instanceof CheckingAccount) {
            CheckingAccount ca = (CheckingAccount) a;
            sb.append(String.format(Locale.US, ",\"overdraftLimit\":%.2f", ca.getOverdraftLimit()));
            sb.append(String.format(Locale.US, ",\"availableFunds\":%.2f", ca.getBalance() + ca.getOverdraftLimit()));
        }
        sb.append("}");
        return sb.toString();
    }

    private String transactionToJson(Transaction t, String holderName, String accNo) {
        return String.format(Locale.US,
                "{\"id\":\"%s\",\"type\":\"%s\",\"label\":\"%s\",\"amount\":%.2f,\"formattedAmount\":\"%s\",\"balanceAfter\":%.2f,\"formattedBalanceAfter\":\"%s\",\"timestamp\":\"%s\",\"description\":\"%s\",\"accountNumber\":\"%s\",\"holderName\":\"%s\"}",
                t.getId(),
                t.getType().name(),
                t.getType().getLabel(),
                t.getAmount(),
                SecurityUtil.formatCurrency(t.getAmount()),
                t.getBalanceAfter(),
                SecurityUtil.formatCurrency(t.getBalanceAfter()),
                t.getFormattedTimestamp(),
                escapeJson(t.getDescription()),
                accNo,
                escapeJson(holderName)
        );
    }

    private void sendJsonResponse(HttpExchange exchange, int statusCode, String json) throws IOException {
        sendResponse(exchange, statusCode, "application/json; charset=utf-8", json);
    }

    private void sendResponse(HttpExchange exchange, int statusCode, String contentType, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        applySecurityAndCorsHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private Map<String, String> parseJsonBody(HttpExchange exchange) throws IOException {
        InputStream is = exchange.getRequestBody();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int nRead;
        byte[] data = new byte[1024];
        while ((nRead = is.read(data, 0, data.length)) != -1) {
            buffer.write(data, 0, nRead);
        }
        String body = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        return parseSimpleJson(body);
    }

    private Map<String, String> parseSimpleJson(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null || json.trim().isEmpty()) return map;

        Pattern pattern = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(?:\"([^\"]*)\"|([0-9.-]+|true|false|null))");
        Matcher matcher = pattern.matcher(json);
        while (matcher.find()) {
            String key = matcher.group(1);
            String val = matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            map.put(key, val);
        }
        return map;
    }

    private Map<String, String> parseQueryParams(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null) return result;
        for (String param : query.split("&")) {
            String[] entry = param.split("=", 2);
            if (entry.length > 1) {
                try {
                    result.put(entry[0], URLDecoder.decode(entry[1], StandardCharsets.UTF_8.name()));
                } catch (UnsupportedEncodingException ignored) {}
            } else {
                result.put(entry[0], "");
            }
        }
        return result;
    }

    private double parseDouble(String str, double def) {
        if (str == null) return def;
        try {
            return Double.parseDouble(str.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private String getMimeType(String fileName) {
        String name = fileName.toLowerCase();
        if (name.endsWith(".html") || name.endsWith(".htm")) return "text/html; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".json")) return "application/json; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".ico")) return "image/x-icon";
        return "text/plain; charset=utf-8";
    }
}
