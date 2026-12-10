package com.myxpends.controller.api;

import com.myxpends.dto.ChangePasswordRequest;
import com.myxpends.dto.CurrentUserDto;
import com.myxpends.service.UserAccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AccountApiController {

    private final UserAccountService userAccountService;

    public AccountApiController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping("/me")
    public CurrentUserDto me(@AuthenticationPrincipal UserDetails user) {
        return new CurrentUserDto(user.getUsername());
    }

    /** 204 on success; 400 with a readable message when a rule is broken. */
    @PostMapping("/account/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal UserDetails user,
                                               @RequestBody ChangePasswordRequest request) {
        userAccountService.changePassword(user.getUsername(), request);
        return ResponseEntity.noContent().build();
    }
}
