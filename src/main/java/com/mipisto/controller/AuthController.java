package com.mipisto.controller;

import com.mipisto.dto.SetupRequest;
import com.mipisto.exception.AccountException;
import com.mipisto.service.LoginAttemptService;
import com.mipisto.service.UserAccountService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Sign-in page and first-run account creation. Spring Security handles POST /login and /logout; the password change lives in the API. */
@Controller
public class AuthController {

    private final UserAccountService userAccountService;
    private final LoginAttemptService loginAttempts;

    public AuthController(UserAccountService userAccountService, LoginAttemptService loginAttempts) {
        this.loginAttempts = loginAttempts;
        this.userAccountService = userAccountService;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("wait", loginAttempts.secondsToWait());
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
}
