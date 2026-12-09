package com.bank.model;

/**
 * Enum representing supported bank account types.
 */
public enum AccountType {
    SAVINGS("Savings Account"),
    CHECKING("Checking / Current Account");

    private final String displayName;

    AccountType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
