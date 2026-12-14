package com.mipisto.service.impl;

import com.mipisto.dto.ChangePasswordRequest;
import com.mipisto.dto.SetupRequest;
import com.mipisto.entity.AppUser;
import com.mipisto.exception.AccountException;
import com.mipisto.repository.AppUserRepository;
import com.mipisto.service.UserAccountService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

@Service
public class UserAccountServiceImpl implements UserAccountService, UserDetailsService {

    static final int MIN_PASSWORD_LENGTH = 12;
    /** BCrypt only uses the first 72 bytes, and Spring Security rejects longer input. */
    static final int MAX_PASSWORD_BYTES = 72;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,50}");

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PersistentTokenRepository rememberMeTokens;
    private final Clock clock;

    /** Accounts are never deleted from the app, so once true this stays true (saves a query per request). */
    private final AtomicBoolean userExists = new AtomicBoolean();

    public UserAccountServiceImpl(AppUserRepository userRepository, PasswordEncoder passwordEncoder,
                                  PersistentTokenRepository rememberMeTokens, Clock clock) {
        this.clock = clock;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.rememberMeTokens = rememberMeTokens;
    }

    @Override
    public boolean hasAnyUser() {
        if (!userExists.get() && userRepository.count() > 0) {
            userExists.set(true);
        }
        return userExists.get();
    }

    @Override
    @Transactional
    public synchronized void createFirstUser(SetupRequest request) {
        if (hasAnyUser()) {
            throw new AccountException("An account already exists. Sign in instead.");
        }
        String username = request.username() == null ? "" : request.username().trim();
        if (!USERNAME.matcher(username).matches()) {
            throw new AccountException("Username: 3 to 50 characters, letters, digits, dot, dash or underscore.");
        }
        checkNewPassword(request.password(), request.confirmPassword());
        userRepository.save(new AppUser(username, passwordEncoder.encode(request.password()), clock.instant()));
        userExists.set(true);
    }

    @Override
    @Transactional
    public void changePassword(String username, ChangePasswordRequest request) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AccountException("Account not found. Sign in again."));
        if (request.currentPassword() == null
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new AccountException("The current password is not correct.");
        }
        checkNewPassword(request.newPassword(), request.confirmPassword());
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        rememberMeTokens.removeUserTokens(username);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
        return User.withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .roles("OWNER")
                .build();
    }

    private static void checkNewPassword(String password, String confirmation) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AccountException("Password: at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AccountException("Password: at most " + MAX_PASSWORD_BYTES + " bytes (about 70 plain characters).");
        }
        if (!password.equals(confirmation)) {
            throw new AccountException("The two passwords do not match.");
        }
    }
}
