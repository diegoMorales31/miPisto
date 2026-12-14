package com.mipisto.service;

import com.mipisto.dto.BankConnectionDto;
import com.mipisto.dto.enablebanking.AspspDto;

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
     * Handles the bank's redirect back to MiPisto: checks {@code state}, creates the session
     * and stores the accounts.
     *
     * @return number of accounts linked
     * @throws com.mipisto.exception.BankConnectionException if the login failed or the callback is invalid
     */
    int completeConnection(String code, String state, String error, String errorDescription);

    /**
     * Stops reading a bank: closes its session at Enable Banking (best effort; the bank consent is closed
     * "if possible") and marks it disconnected. Transactions already imported stay.
     *
     * @throws com.mipisto.exception.ResourceNotFoundException if no connection with that id is shown on the Bank page
     */
    void disconnect(Long id);

    /** Active connections and ones the bank ended (to reconnect), newest first. */
    List<BankConnectionDto> findActive();
}
