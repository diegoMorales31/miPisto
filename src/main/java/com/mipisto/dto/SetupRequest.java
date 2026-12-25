package com.mipisto.dto;

/** Form data of the "Create your account" page. code is the one in the server log. Rules are checked in UserAccountService. */
public record SetupRequest(String username, String password, String confirmPassword, String code) {
}
