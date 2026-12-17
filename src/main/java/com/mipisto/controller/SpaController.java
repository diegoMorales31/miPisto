package com.mipisto.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The React app's pages. Each one returns the same index.html (built from frontend/ into
 * static/), and React Router shows the right screen; this makes reloads and bookmarks work.
 */
@Controller
public class SpaController {

    @GetMapping({"/", "/transactions", "/budget", "/plans", "/bank", "/account"})
    public String app() {
        return "forward:/index.html";
    }
}
