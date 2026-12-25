package com.mipisto.controller.api;

import com.mipisto.dto.ChangePasswordRequest;
import com.mipisto.dto.CurrentUserDto;
import com.mipisto.service.CurrentDevice;
import com.mipisto.service.UserAccountService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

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
                                               @RequestBody ChangePasswordRequest request,
                                               HttpServletRequest http) {
        userAccountService.changePassword(user.getUsername(), request, currentDevice(http));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/account/sign-out-others")
    public ResponseEntity<Void> signOutOthers(@AuthenticationPrincipal UserDetails user, HttpServletRequest http) {
        userAccountService.signOutOtherDevices(user.getUsername(), currentDevice(http));
        return ResponseEntity.noContent().build();
    }

    private static CurrentDevice currentDevice(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Cookie cookie = WebUtils.getCookie(request, "remember-me");
        return new CurrentDevice(session == null ? null : session.getId(),
                cookie == null ? null : rememberMeSeries(cookie.getValue()));
    }

    /** Spring Security's cookie is Base64 of "series:token", each URL-encoded; null when it is not one. */
    private static String rememberMeSeries(String cookie) {
        try {
            String text = new String(Base64.getDecoder().decode(cookie), StandardCharsets.UTF_8);
            return URLDecoder.decode(text.split(":")[0], StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
