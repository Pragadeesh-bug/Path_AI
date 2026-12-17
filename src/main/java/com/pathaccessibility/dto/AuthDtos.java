package com.pathaccessibility.dto;

import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

public class AuthDtos {

    @Data
    public static class RegisterRequest {
        @NotBlank @Size(min = 3, max = 50)
        private String username;
        @NotBlank @Size(max = 120)
        private String fullName;
        @NotBlank @Email
        private String email;
        @NotBlank @Size(min = 6, max = 100)
        private String password;
        private MobilityProfileType defaultProfile;
    }

    @Data
    public static class LoginRequest {
        @NotBlank
        private String username;
        @NotBlank
        private String password;
    }

    @Data
    public static class ProfileUpdateRequest {
        private MobilityProfileType defaultProfile;
        private Boolean avoidStairs;
        private Boolean preferRamps;
        private Boolean avoidUnevenSurface;
        private Boolean avoidUnknownSegments;
    }

    @Data
    @Builder
    public static class UserProfileDto {
        private Long id;
        private String username;
        private String fullName;
        private String email;
        private UserRole role;
        private MobilityProfileType defaultProfile;
        private boolean avoidStairs;
        private boolean preferRamps;
        private boolean avoidUnevenSurface;
        private boolean avoidUnknownSegments;
    }

    @Data
    @Builder
    public static class AuthResponse {
        private String token;
        private UserProfileDto user;
    }
}
