package com.myxpends.dto;

/** Form data of the "Create your account" page. Rules are checked in UserAccountService. */
public record SetupRequest(String username, String password, String confirmPassword) {
}
