package com.mipisto.service;

import com.mipisto.dto.ChangePasswordRequest;
import com.mipisto.dto.SetupRequest;

public interface UserAccountService {

    /** True once the account has been created; until then every page leads to /setup. */
    boolean hasAnyUser();

    /**
     * Creates the one account. Allowed only while no account exists.
     *
     * @throws com.mipisto.exception.AccountException when a rule is broken the setup code is wrong or an account already exists
     */
    void createFirstUser(SetupRequest request);

    /**
     * Changes the password after checking the current one, and signs out every other device.
     *
     * @throws com.mipisto.exception.AccountException when a rule is broken or the current password is wrong
     */
    void changePassword(String username, ChangePasswordRequest request, CurrentDevice device);

    /** Ends every other session of the user and forgets the other browsers kept signed in. */
    void signOutOtherDevices(String username, CurrentDevice device);
}
