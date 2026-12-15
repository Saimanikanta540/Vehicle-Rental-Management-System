package com.wtn.user.dto;

import com.wtn.user.entity.Profile;
import jakarta.validation.constraints.*;

public final class ProfileDtos {
    private ProfileDtos() {}

    public record Create(@NotBlank @Size(max = 100) String name,
                         @NotNull @Pattern(regexp = "[0-9]{7,15}") String phone) {}

    public record Update(@NotBlank @Size(max = 100) String name,
                         @NotNull @Pattern(regexp = "[0-9]{7,15}") String phone,
                         @NotNull @PositiveOrZero Long version) {}

    public record View(String userId, String name, String phone, long version) {
        public static View from(Profile profile) {
            return new View(profile.getUserId().toString(), profile.getName(),
                profile.getPhone(), profile.getVersion());
        }
    }
}
