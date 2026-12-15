package com.wtn.auth.dto;

import com.wtn.auth.entity.Role;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class AuthDtos {
    private AuthDtos() {}

    private static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean validPassword(String password) {
        return password != null && password.codePointCount(0, password.length()) >= 12
            && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public record Register(@NotBlank @Size(max = 100) String name,
                           @NotBlank @Email @Size(max = 100) String email,
                           @NotBlank @Pattern(regexp = "[0-9]{7,15}") String phone,
                           @NotBlank String password) {
        public Register {
            email = normalize(email);
            if (name != null) name = name.strip();
            if (phone != null) phone = phone.strip();
        }

        @AssertTrue(message = "Use at least 12 characters and at most 72 UTF-8 bytes")
        public boolean isPasswordValid() { return validPassword(password); }
    }

    public record Login(@NotBlank @Email @Size(max = 100) String email, @NotBlank String password) {
        public Login { email = normalize(email); }

        @AssertTrue(message = "Use at least 12 characters and at most 72 UTF-8 bytes")
        public boolean isPasswordValid() { return validPassword(password); }
    }

    public record Registration(String userId, String profileStatus) {}
    public record Access(boolean enabled, Role role, String profileStatus) {}

    public record Token(String accessToken, String tokenType, long expiresIn, String userId, Role role) {}
}
