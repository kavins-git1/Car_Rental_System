package com.carrental.dto.auth;

import com.carrental.entity.User;
import com.carrental.enums.States.*;
import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {}

    public record Register(@NotBlank @Size(max=100) String name, @NotBlank @Email @Size(max=254) String email,
                           @NotBlank @Size(min=12,max=72) String password) {}
    public record Login(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}
    public record AccountView(long id, String name, String email, Role role, Account status) {
        public static AccountView of(User user) {
            return new AccountView(user.id, user.name, user.email, user.role, user.status);
        }
    }
    public record SessionView(String accessToken, AccountView user) {}
    public record ChangeAccount(@NotNull Account status) {}
}
