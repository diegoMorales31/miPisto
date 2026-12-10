package com.myxpends.dto;

/** Form data of the "Change password" form. Rules are checked in UserAccountService. */
public record ChangePasswordRequest(String currentPassword, String newPassword, String confirmPassword) {
}
