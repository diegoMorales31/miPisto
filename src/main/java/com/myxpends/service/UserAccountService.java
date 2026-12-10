package com.myxpends.service;

import com.myxpends.dto.ChangePasswordRequest;
import com.myxpends.dto.SetupRequest;

public interface UserAccountService {

    /** True once the account has been created; until then every page leads to /setup. */
    boolean hasAnyUser();

    /**
     * Creates the one account. Allowed only while no account exists.
     *
     * @throws com.myxpends.exception.AccountException when a rule is broken or an account already exists
     */
    void createFirstUser(SetupRequest request);

    /**
     * Changes the password after checking the current one, and signs out "remember me" sessions.
     *
     * @throws com.myxpends.exception.AccountException when a rule is broken or the current password is wrong
     */
    void changePassword(String username, ChangePasswordRequest request);
}
