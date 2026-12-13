package com.myxpends.service;

import com.myxpends.dto.BankConnectionDto;
import com.myxpends.dto.enablebanking.AspspDto;

import java.util.List;

public interface BankConnectionService {

    /** Banks of the configured country that support the configured customer type. */
    List<AspspDto> availableBanks();

    /**
     * Starts a bank login.
     *
     * @return the bank's login URL to send the user to
     */
    String startConnection(String bankName);

    /**
     * Handles the bank's redirect back to myXpends: checks {@code state}, creates the session
     * and stores the accounts.
     *
     * @return number of accounts linked
     * @throws com.myxpends.exception.BankConnectionException if the login failed or the callback is invalid
     */
    int completeConnection(String code, String state, String error, String errorDescription);

    /** Active connections and ones the bank ended (to reconnect), newest first. */
    List<BankConnectionDto> findActive();
}
