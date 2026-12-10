package com.myxpends.controller;

import com.myxpends.dto.ChangePasswordRequest;
import com.myxpends.dto.SetupRequest;
import com.myxpends.exception.AccountException;
import com.myxpends.service.UserAccountService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Sign-in page, first-run account creation and password change. Spring Security handles POST /login and /logout. */
@Controller
public class AuthController {

    private final UserAccountService userAccountService;

    public AuthController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/setup")
    public String setupForm() {
        return "setup";
    }

    @PostMapping("/setup")
    public String setup(@ModelAttribute SetupRequest request, Model model, RedirectAttributes redirect) {
        try {
            userAccountService.createFirstUser(request);
        } catch (AccountException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("username", request.username());
            return "setup";
        }
        redirect.addFlashAttribute("message", "Account created. Sign in with your new password.");
        return "redirect:/login";
    }

    @GetMapping("/account")
    public String account(@AuthenticationPrincipal UserDetails user, Model model) {
        model.addAttribute("username", user.getUsername());
        return "account";
    }

    @PostMapping("/account/password")
    public String changePassword(@AuthenticationPrincipal UserDetails user,
                                 @ModelAttribute ChangePasswordRequest request,
                                 RedirectAttributes redirect) {
        try {
            userAccountService.changePassword(user.getUsername(), request);
            redirect.addFlashAttribute("message", "Password changed.");
        } catch (AccountException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/account";
    }
}
