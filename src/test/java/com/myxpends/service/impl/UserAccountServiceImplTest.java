package com.myxpends.service.impl;

import com.myxpends.dto.ChangePasswordRequest;
import com.myxpends.dto.SetupRequest;
import com.myxpends.entity.AppUser;
import com.myxpends.exception.AccountException;
import com.myxpends.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAccountServiceImplTest {

    private static final String GOOD = "correct horse battery";

    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Mock
    private AppUserRepository userRepository;
    @Mock
    private PersistentTokenRepository tokens;

    private UserAccountServiceImpl service() {
        return new UserAccountServiceImpl(userRepository, encoder, tokens);
    }

    @Test
    void createsFirstUserWithHashedPassword() {
        when(userRepository.count()).thenReturn(0L);
        UserAccountServiceImpl service = service();

        service.createFirstUser(new SetupRequest(" diego ", GOOD, GOOD));

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("diego");
        assertThat(saved.getValue().getPasswordHash()).startsWith("{bcrypt}").doesNotContain(GOOD);
        assertThat(encoder.matches(GOOD, saved.getValue().getPasswordHash())).isTrue();
        assertThat(service.hasAnyUser()).isTrue();
    }

    @Test
    void refusesSecondAccount() {
        when(userRepository.count()).thenReturn(1L);
        assertThatThrownBy(() -> service().createFirstUser(new SetupRequest("other", GOOD, GOOD)))
                .isInstanceOf(AccountException.class).hasMessageContaining("already exists");
        verify(userRepository, never()).save(any());
    }

    @Test
    void enforcesPasswordRules() {
        when(userRepository.count()).thenReturn(0L);
        UserAccountServiceImpl service = service();
        assertThatThrownBy(() -> service.createFirstUser(new SetupRequest("diego", "short", "short")))
                .hasMessageContaining("at least 12");
        assertThatThrownBy(() -> service.createFirstUser(new SetupRequest("diego", GOOD, GOOD + "x")))
                .hasMessageContaining("do not match");
        String tooLong = "ñ".repeat(40); // 80 bytes in UTF-8
        assertThatThrownBy(() -> service.createFirstUser(new SetupRequest("diego", tooLong, tooLong)))
                .hasMessageContaining("72 bytes");
        assertThatThrownBy(() -> service.createFirstUser(new SetupRequest("di ego", GOOD, GOOD)))
                .hasMessageContaining("Username");
        verify(userRepository, never()).save(any());
    }

    @Test
    void changesPasswordOnlyWithCorrectCurrentPasswordAndDropsRememberMeTokens() {
        AppUser user = new AppUser("diego", encoder.encode(GOOD));
        when(userRepository.findByUsername("diego")).thenReturn(Optional.of(user));
        UserAccountServiceImpl service = service();

        assertThatThrownBy(() -> service.changePassword("diego",
                new ChangePasswordRequest("wrong password!", "a brand new password", "a brand new password")))
                .hasMessageContaining("current password");
        verify(tokens, never()).removeUserTokens(any());

        service.changePassword("diego",
                new ChangePasswordRequest(GOOD, "a brand new password", "a brand new password"));

        assertThat(encoder.matches("a brand new password", user.getPasswordHash())).isTrue();
        verify(tokens).removeUserTokens("diego");
    }
}
