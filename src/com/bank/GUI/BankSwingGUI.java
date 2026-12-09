package com.bank.ui;

import com.bank.model.*;
import com.bank.service.BankService;
import com.bank.service.SecurityUtil;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.Collection;
import java.util.List;

/**
 * Modern Swing GUI Desktop Application for Apex Trust Bank.
 */
public class BankSwingGUI extends JFrame {
    private final BankService bankService;
    private final CardLayout cardLayout;
    private final JPanel mainContainer;

    // Active User
    private Account currentAccount;

    // UI Components for Dashboard
    private JLabel lblWelcome;
    private JLabel lblAccountNo;
    private JLabel lblAccountType;
    private JLabel lblBalance;
    private DefaultTableModel transactionTableModel;

    public BankSwingGUI(BankService bankService) {
        this.bankService = bankService;

        setTitle("IUW Banking - Digital Banking Portal");
        setSize(850, 620);
        setMinimumSize(new Dimension(800, 550));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // Try setting system look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        cardLayout = new CardLayout();
        mainContainer = new JPanel(cardLayout);

        mainContainer.add(createLoginPanel(), "LOGIN");
        mainContainer.add(createDashboardPanel(), "DASHBOARD");

        add(mainContainer);
        showCard("LOGIN");
    }

    private void showCard(String name) {
        cardLayout.show(mainContainer, name);
    }

    // -------------------------------------------------------------
    // LOGIN PANEL
    // -------------------------------------------------------------
    private JPanel createLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(new Color(243, 244, 246));

        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(229, 231, 235), 1, true),
                new EmptyBorder(35, 40, 35, 40)
        ));
        card.setPreferredSize(new Dimension(420, 520));

        // Header Title
        JLabel title = new JLabel("IUW BANKING");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        title.setForeground(new Color(30, 58, 138));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("Secure Online Banking Portal");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subtitle.setForeground(new Color(107, 114, 128));
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        card.add(title);
        card.add(Box.createVerticalStrut(5));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(25));

        // Account Number Input
        JLabel lblAcc = new JLabel("Account Number");
        lblAcc.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblAcc.setAlignmentX(Component.LEFT_ALIGNMENT);
        JTextField txtAccount = new JTextField();
        txtAccount.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        txtAccount.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        // PIN Input
        JLabel lblPin = new JLabel("8-Digit Security PIN");
        lblPin.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblPin.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPasswordField txtPin = new JPasswordField();
        txtPin.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        txtPin.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        card.add(lblAcc);
        card.add(Box.createVerticalStrut(6));
        card.add(txtAccount);
        card.add(Box.createVerticalStrut(15));
        card.add(lblPin);
        card.add(Box.createVerticalStrut(6));
        card.add(txtPin);
        card.add(Box.createVerticalStrut(25));

        // Login Button
        JButton btnLogin = new JButton("Secure Login");
        btnLogin.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnLogin.setBackground(new Color(37, 99, 235));
        btnLogin.setForeground(Color.WHITE);
        btnLogin.setFocusPainted(false);
        btnLogin.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnLogin.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        btnLogin.setAlignmentX(Component.CENTER_ALIGNMENT);

        btnLogin.addActionListener(e -> {
            String acc = txtAccount.getText().trim();
            String pin = new String(txtPin.getPassword()).trim();
            if (acc.isEmpty() || pin.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please enter both Account Number and PIN.", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            Account account = bankService.authenticate(acc, pin);
            if (account != null) {
                currentAccount = account;
                txtAccount.setText("");
                txtPin.setText("");
                updateDashboard();
                showCard("DASHBOARD");
            } else {
                JOptionPane.showMessageDialog(this, "Invalid Account Number or PIN.", "Login Failed", JOptionPane.ERROR_MESSAGE);
            }
        });

        // Register Button
        JButton btnRegister = new JButton("Open New Account");
        btnRegister.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        btnRegister.setForeground(new Color(37, 99, 235));
        btnRegister.setBackground(Color.WHITE);
        btnRegister.setBorderPainted(false);
        btnRegister.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnRegister.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnRegister.addActionListener(e -> openRegistrationDialog());

        // Admin overview button
        JButton btnAdmin = new JButton("Bank Admin Overview");
        btnAdmin.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btnAdmin.setForeground(new Color(75, 85, 99));
        btnAdmin.setBorderPainted(false);
        btnAdmin.setContentAreaFilled(false);
        btnAdmin.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnAdmin.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnAdmin.addActionListener(e -> showAdminDialog());

        card.add(btnLogin);
        card.add(Box.createVerticalStrut(10));
        card.add(btnRegister);
        card.add(Box.createVerticalStrut(10));
        card.add(btnAdmin);

        panel.add(card);
        return panel;
    }

    // -------------------------------------------------------------
    // DASHBOARD PANEL
    // -------------------------------------------------------------
    private JPanel createDashboardPanel() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(new Color(243, 244, 246));
        panel.setBorder(new EmptyBorder(20, 25, 20, 25));

        // Top Navigation Bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);

        JPanel infoLeft = new JPanel();
        infoLeft.setLayout(new BoxLayout(infoLeft, BoxLayout.Y_AXIS));
        infoLeft.setOpaque(false);

        lblWelcome = new JLabel("Welcome, Customer");
        lblWelcome.setFont(new Font("Segoe UI", Font.BOLD, 20));
        lblWelcome.setForeground(new Color(17, 24, 39));

        JPanel subInfo = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        subInfo.setOpaque(false);
        lblAccountNo = new JLabel("Acc: #000000");
        lblAccountNo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblAccountNo.setForeground(new Color(107, 114, 128));

        lblAccountType = new JLabel("SAVINGS");
        lblAccountType.setFont(new Font("Segoe UI", Font.BOLD, 11));
        lblAccountType.setForeground(new Color(30, 58, 138));
        lblAccountType.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(191, 219, 254), 1, true),
                new EmptyBorder(2, 6, 2, 6)
        ));

        subInfo.add(lblAccountNo);
        subInfo.add(lblAccountType);

        infoLeft.add(lblWelcome);
        infoLeft.add(Box.createVerticalStrut(4));
        infoLeft.add(subInfo);

        JButton btnLogout = new JButton("Logout");
        btnLogout.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnLogout.setBackground(new Color(239, 68, 68));
        btnLogout.setForeground(Color.WHITE);
        btnLogout.setFocusPainted(false);
        btnLogout.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnLogout.addActionListener(e -> {
            currentAccount = null;
            showCard("LOGIN");
        });

        topBar.add(infoLeft, BorderLayout.WEST);
        topBar.add(btnLogout, BorderLayout.EAST);

        panel.add(topBar, BorderLayout.NORTH);

        // Center Content: Balance Card + Actions + History
        JPanel center = new JPanel(new BorderLayout(15, 15));
        center.setOpaque(false);

        // Top Center: Balance Widget & Action Buttons
        JPanel middleTop = new JPanel(new GridLayout(1, 2, 15, 0));
        middleTop.setOpaque(false);

        // Balance Card
        JPanel balanceCard = new JPanel();
        balanceCard.setLayout(new BoxLayout(balanceCard, BoxLayout.Y_AXIS));
        balanceCard.setBackground(new Color(30, 58, 138));
        balanceCard.setBorder(new EmptyBorder(20, 20, 20, 20));

        JLabel lblBalTitle = new JLabel("AVAILABLE BALANCE");
        lblBalTitle.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblBalTitle.setForeground(new Color(191, 219, 254));

        lblBalance = new JLabel("LKR 0.00");
        lblBalance.setFont(new Font("Segoe UI", Font.BOLD, 28));
        lblBalance.setForeground(Color.WHITE);

        balanceCard.add(lblBalTitle);
        balanceCard.add(Box.createVerticalStrut(10));
        balanceCard.add(lblBalance);

        // Action Buttons Card
        JPanel actionCard = new JPanel(new GridLayout(2, 2, 10, 10));
        actionCard.setOpaque(false);

        JButton btnDeposit = createActionButton("Deposit Funds", new Color(16, 185, 129));
        btnDeposit.addActionListener(e -> handleDepositAction());

        JButton btnWithdraw = createActionButton("Withdraw Funds", new Color(245, 158, 11));
        btnWithdraw.addActionListener(e -> handleWithdrawAction());

        JButton btnTransfer = createActionButton("Transfer Money", new Color(59, 130, 246));
        btnTransfer.addActionListener(e -> handleTransferAction());

        JButton btnChangePin = createActionButton("Change PIN", new Color(107, 114, 128));
        btnChangePin.addActionListener(e -> handleChangePinAction());

        actionCard.add(btnDeposit);
        actionCard.add(btnWithdraw);
        actionCard.add(btnTransfer);
        actionCard.add(btnChangePin);

        middleTop.add(balanceCard);
        middleTop.add(actionCard);

        center.add(middleTop, BorderLayout.NORTH);

        // Bottom Center: Transactions Table
        JPanel tablePanel = new JPanel(new BorderLayout(5, 5));
        tablePanel.setBackground(Color.WHITE);
        tablePanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(229, 231, 235), 1, true),
                new EmptyBorder(10, 10, 10, 10)
        ));

        JLabel tblTitle = new JLabel("Recent Transactions");
        tblTitle.setFont(new Font("Segoe UI", Font.BOLD, 15));
        tblTitle.setForeground(new Color(31, 41, 55));
        tablePanel.add(tblTitle, BorderLayout.NORTH);

        String[] columns = {"TXN ID", "Date & Time", "Type", "Amount", "Balance After", "Description"};
        transactionTableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        JTable table = new JTable(transactionTableModel);
        table.setRowHeight(28);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(243, 244, 246));

        // Align numeric columns to right
        DefaultTableCellRenderer rightRenderer = new DefaultTableCellRenderer();
        rightRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        table.getColumnModel().getColumn(3).setCellRenderer(rightRenderer);
        table.getColumnModel().getColumn(4).setCellRenderer(rightRenderer);

        JScrollPane scrollPane = new JScrollPane(table);
        tablePanel.add(scrollPane, BorderLayout.CENTER);

        center.add(tablePanel, BorderLayout.CENTER);
        panel.add(center, BorderLayout.CENTER);

        return panel;
    }

    private JButton createActionButton(String text, Color bg) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void updateDashboard() {
        if (currentAccount == null) return;

        lblWelcome.setText("Welcome, " + currentAccount.getAccountHolderName());
        lblAccountNo.setText("Acc: #" + currentAccount.getAccountNumber());
        lblAccountType.setText(currentAccount.getAccountType().name());
        lblBalance.setText(SecurityUtil.formatCurrency(currentAccount.getBalance()));

        // Populate table
        transactionTableModel.setRowCount(0);
        List<Transaction> txns = currentAccount.getTransactions();
        for (int i = txns.size() - 1; i >= 0; i--) {
            Transaction t = txns.get(i);
            transactionTableModel.addRow(new Object[]{
                    t.getId(),
                    t.getFormattedTimestamp(),
                    t.getType().getLabel(),
                    SecurityUtil.formatCurrency(t.getAmount()),
                    SecurityUtil.formatCurrency(t.getBalanceAfter()),
                    t.getDescription()
            });
        }
    }

    // -------------------------------------------------------------
    // ACTION HANDLERS
    // -------------------------------------------------------------
    private void handleDepositAction() {
        String input = JOptionPane.showInputDialog(this, "Enter amount to deposit (LKR):", "Deposit Funds", JOptionPane.QUESTION_MESSAGE);
        if (input == null || input.trim().isEmpty()) return;

        try {
            double amount = Double.parseDouble(input.trim());
            if (amount <= 0) {
                JOptionPane.showMessageDialog(this, "Amount must be greater than 0.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            boolean ok = bankService.deposit(currentAccount.getAccountNumber(), amount, "Counter Deposit");
            if (ok) {
                JOptionPane.showMessageDialog(this, "Successfully deposited " + SecurityUtil.formatCurrency(amount) + "!", "Deposit Success", JOptionPane.INFORMATION_MESSAGE);
                updateDashboard();
            } else {
                JOptionPane.showMessageDialog(this, "Deposit operation failed.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Invalid number entered.", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleWithdrawAction() {
        String input = JOptionPane.showInputDialog(this, "Enter amount to withdraw (LKR):", "Withdraw Funds", JOptionPane.QUESTION_MESSAGE);
        if (input == null || input.trim().isEmpty()) return;

        try {
            double amount = Double.parseDouble(input.trim());
            if (amount <= 0) {
                JOptionPane.showMessageDialog(this, "Amount must be greater than 0.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (!currentAccount.canWithdraw(amount)) {
                JOptionPane.showMessageDialog(this, "Insufficient funds or account limits violated!", "Transaction Denied", JOptionPane.WARNING_MESSAGE);
                return;
            }

            boolean ok = bankService.withdraw(currentAccount.getAccountNumber(), amount, "ATM Withdrawal");
            if (ok) {
                JOptionPane.showMessageDialog(this, "Successfully withdrawn " + SecurityUtil.formatCurrency(amount) + "!", "Withdrawal Success", JOptionPane.INFORMATION_MESSAGE);
                updateDashboard();
            } else {
                JOptionPane.showMessageDialog(this, "Withdrawal operation failed.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Invalid number entered.", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleTransferAction() {
        JPanel form = new JPanel(new GridLayout(3, 2, 8, 8));
        JTextField txtRecipient = new JTextField();
        JTextField txtAmount = new JTextField();
        JTextField txtRemarks = new JTextField();

        form.add(new JLabel("Recipient Account Number:"));
        form.add(txtRecipient);
        form.add(new JLabel("Amount (LKR):"));
        form.add(txtAmount);
        form.add(new JLabel("Remarks / Note:"));
        form.add(txtRemarks);

        int res = JOptionPane.showConfirmDialog(this, form, "Transfer Funds", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            String toAcc = txtRecipient.getText().trim();
            if (toAcc.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Recipient account cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (toAcc.equals(currentAccount.getAccountNumber())) {
                JOptionPane.showMessageDialog(this, "Cannot transfer funds to the same account.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                double amount = Double.parseDouble(txtAmount.getText().trim());
                if (amount <= 0) {
                    JOptionPane.showMessageDialog(this, "Amount must be positive.", "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                Account target = bankService.getAccount(toAcc);
                if (target == null) {
                    JOptionPane.showMessageDialog(this, "Recipient account does not exist.", "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                if (!currentAccount.canWithdraw(amount)) {
                    JOptionPane.showMessageDialog(this, "Insufficient balance to transfer funds.", "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                int confirm = JOptionPane.showConfirmDialog(this,
                        "Confirm transfer of " + SecurityUtil.formatCurrency(amount) + " to " + target.getAccountHolderName() + " (Acc #" + toAcc + ")?",
                        "Confirm Transfer", JOptionPane.YES_NO_OPTION);

                if (confirm == JOptionPane.YES_OPTION) {
                    boolean ok = bankService.transferFunds(currentAccount.getAccountNumber(), toAcc, amount, txtRemarks.getText().trim());
                    if (ok) {
                        JOptionPane.showMessageDialog(this, "Transfer completed successfully!", "Success", JOptionPane.INFORMATION_MESSAGE);
                        updateDashboard();
                    } else {
                        JOptionPane.showMessageDialog(this, "Transfer failed.", "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Invalid amount entered.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleChangePinAction() {
        JPanel form = new JPanel(new GridLayout(3, 2, 8, 8));
        JPasswordField txtOld = new JPasswordField();
        JPasswordField txtNew = new JPasswordField();
        JPasswordField txtConfirm = new JPasswordField();

        form.add(new JLabel("Current 8-Digit PIN:"));
        form.add(txtOld);
        form.add(new JLabel("New 8-Digit PIN:"));
        form.add(txtNew);
        form.add(new JLabel("Confirm New PIN:"));
        form.add(txtConfirm);

        int res = JOptionPane.showConfirmDialog(this, form, "Change Security PIN", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            String oldPin = new String(txtOld.getPassword()).trim();
            String newPin = new String(txtNew.getPassword()).trim();
            String confirmPin = new String(txtConfirm.getPassword()).trim();

            if (!currentAccount.validatePin(oldPin)) {
                JOptionPane.showMessageDialog(this, "Current PIN is incorrect.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!SecurityUtil.isValidPinFormat(newPin)) {
                JOptionPane.showMessageDialog(this, "New PIN must be exactly 8 digits.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!newPin.equals(confirmPin)) {
                JOptionPane.showMessageDialog(this, "New PIN and confirmation do not match.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            boolean ok = bankService.updatePin(currentAccount.getAccountNumber(), oldPin, newPin);
            if (ok) {
                JOptionPane.showMessageDialog(this, "PIN successfully updated!", "Success", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, "Failed to update PIN.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    // -------------------------------------------------------------
    // REGISTRATION & ADMIN
    // -------------------------------------------------------------
    private void openRegistrationDialog() {
        JPanel form = new JPanel(new GridLayout(6, 2, 8, 8));
        JTextField txtName = new JTextField();
        JTextField txtEmail = new JTextField();
        JTextField txtPhone = new JTextField();
        JComboBox<String> cmbType = new JComboBox<>(new String[]{"Savings Account (5% interest)", "Checking Account (Overdraft LKR 25,000)"});
        JTextField txtDeposit = new JTextField("5000");
        JPasswordField txtPin = new JPasswordField();

        form.add(new JLabel("Full Name:"));
        form.add(txtName);
        form.add(new JLabel("Email Address:"));
        form.add(txtEmail);
        form.add(new JLabel("Phone Number:"));
        form.add(txtPhone);
        form.add(new JLabel("Account Type:"));
        form.add(cmbType);
        form.add(new JLabel("Opening Deposit (LKR):"));
        form.add(txtDeposit);
        form.add(new JLabel("Choose 8-Digit PIN:"));
        form.add(txtPin);

        int res = JOptionPane.showConfirmDialog(this, form, "Open New Account", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            String name = txtName.getText().trim();
            String email = txtEmail.getText().trim();
            String phone = txtPhone.getText().trim();
            String pin = new String(txtPin.getPassword()).trim();

            if (name.isEmpty() || !SecurityUtil.isValidPinFormat(pin)) {
                JOptionPane.showMessageDialog(this, "Name is required and PIN must be 8 numeric digits.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            try {
                double deposit = Double.parseDouble(txtDeposit.getText().trim());
                Account created;
                if (cmbType.getSelectedIndex() == 0) {
                    if (deposit < 1000) {
                        JOptionPane.showMessageDialog(this, "Savings opening deposit must be at least LKR 1,000.", "Error", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    created = bankService.createSavingsAccount(name, email, phone, pin, deposit, 0.05, 1000.0);
                } else {
                    if (deposit < 2000) {
                        JOptionPane.showMessageDialog(this, "Checking opening deposit must be at least LKR 2,000.", "Error", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    created = bankService.createCheckingAccount(name, email, phone, pin, deposit, 25000.0);
                }

                JOptionPane.showMessageDialog(this,
                        "Account Created Successfully!\n\n" +
                        "Account Number: " + created.getAccountNumber() + "\n" +
                        "Holder Name: " + created.getAccountHolderName() + "\n" +
                        "Account Type: " + created.getAccountType().name() + "\n" +
                        "Initial Balance: " + SecurityUtil.formatCurrency(created.getBalance()) + "\n\n" +
                        "Please remember your PIN: " + pin,
                        "Registration Complete",
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Invalid opening deposit amount.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void showAdminDialog() {
        JDialog dlg = new JDialog(this, "Bank Manager / Administrator Overview", true);
        dlg.setSize(750, 450);
        dlg.setLocationRelativeTo(this);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(new EmptyBorder(15, 15, 15, 15));

        Collection<Account> all = bankService.getAllAccounts();
        JLabel lblSummary = new JLabel(String.format("Total Registered Accounts: %d  |  Total Bank Reserves: %s",
                all.size(), SecurityUtil.formatCurrency(bankService.getTotalBankReserves())));
        lblSummary.setFont(new Font("Segoe UI", Font.BOLD, 13));
        content.add(lblSummary, BorderLayout.NORTH);

        String[] cols = {"Acc No", "Holder Name", "Type", "Balance", "Email", "Phone"};
        DefaultTableModel model = new DefaultTableModel(cols, 0);
        for (Account a : all) {
            model.addRow(new Object[]{
                    a.getAccountNumber(),
                    a.getAccountHolderName(),
                    a.getAccountType().name(),
                    SecurityUtil.formatCurrency(a.getBalance()),
                    a.getEmail(),
                    a.getPhoneNumber()
            });
        }
        JTable table = new JTable(model);
        content.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnInterest = new JButton("Apply Monthly Interest to All Savings Accounts");
        btnInterest.addActionListener(e -> {
            int count = bankService.applyMonthlyInterestToAllSavings();
            JOptionPane.showMessageDialog(dlg, "Interest successfully applied to " + count + " savings accounts!", "Interest Applied", JOptionPane.INFORMATION_MESSAGE);
            dlg.dispose();
        });
        bottom.add(btnInterest);
        content.add(bottom, BorderLayout.SOUTH);

        dlg.add(content);
        dlg.setVisible(true);
    }
}
