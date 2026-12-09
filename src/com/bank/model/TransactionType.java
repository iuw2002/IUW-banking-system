package com.bank.model;

/**
 * Enum representing transaction classifications.
 */
public enum TransactionType {
    DEPOSIT("DEPOSIT"),
    WITHDRAWAL("WITHDRAWAL"),
    TRANSFER_IN("TRANSFER IN"),
    TRANSFER_OUT("TRANSFER OUT"),
    INTEREST("INTEREST CREDITED");

    private final String label;

    TransactionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
