package com.modulr.common.exceptions;

/**
 * Thrown when an account has insufficient funds for a payment.
 */
public class InsufficientFundsException extends RuntimeException {
    private final String accountId;
    public InsufficientFundsException(String accountId) {
        super("Insufficient funds for account: " + accountId);
        this.accountId = accountId;
    }
    public String getAccountId() { return accountId; }
}
