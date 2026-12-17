package com.pathaccessibility.service;

import com.pathaccessibility.dto.AuthDtos.*;
import com.pathaccessibility.entity.AppUser;
import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.UserRole;
import com.pathaccessibility.repository.AppUserRepository;
import com.pathaccessibility.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        if (userRepository.existsByUsername(req.getUsername().trim())) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (userRepository.existsByEmail(req.getEmail().trim().toLowerCase())) {
            throw new IllegalArgumentException("Email already registered");
        }

        MobilityProfileType profile = req.getDefaultProfile() != null
                ? req.getDefaultProfile()
                : MobilityProfileType.WHEELCHAIR;

        AppUser user = AppUser.builder()
                .username(req.getUsername().trim())
                .fullName(req.getFullName().trim())
                .email(req.getEmail().trim().toLowerCase())
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .role(UserRole.USER)
                .defaultProfile(profile)
                .avoidStairs(profile == MobilityProfileType.WHEELCHAIR || profile == MobilityProfileType.STEP_FREE)
                .preferRamps(profile == MobilityProfileType.WHEELCHAIR || profile == MobilityProfileType.STEP_FREE)
                .avoidUnevenSurface(profile != MobilityProfileType.GENERAL_PEDESTRIAN)
                .avoidUnknownSegments(profile == MobilityProfileType.WHEELCHAIR)
                .build();

        user = userRepository.save(user);
        String token = tokenService.generateToken(user.getUsername(), user.getRole());
        return AuthResponse.builder()
                .token(token)
                .user(toDto(user))
                .build();
    }

    public AuthResponse login(LoginRequest req) {
        AppUser user = userRepository.findByUsername(req.getUsername().trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));

        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid username or password");
        }

        String token = tokenService.generateToken(user.getUsername(), user.getRole());
        return AuthResponse.builder()
                .token(token)
                .user(toDto(user))
                .build();
    }

    public UserProfileDto getProfile(String username) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return toDto(user);
    }

    @Transactional
    public UserProfileDto updateProfile(String username, ProfileUpdateRequest req) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (req.getDefaultProfile() != null) user.setDefaultProfile(req.getDefaultProfile());
        if (req.getAvoidStairs() != null) user.setAvoidStairs(req.getAvoidStairs());
        if (req.getPreferRamps() != null) user.setPreferRamps(req.getPreferRamps());
        if (req.getAvoidUnevenSurface() != null) user.setAvoidUnevenSurface(req.getAvoidUnevenSurface());
        if (req.getAvoidUnknownSegments() != null) user.setAvoidUnknownSegments(req.getAvoidUnknownSegments());

        return toDto(userRepository.save(user));
    }

    public static UserProfileDto toDto(AppUser user) {
        return UserProfileDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .defaultProfile(user.getDefaultProfile())
                .avoidStairs(user.isAvoidStairs())
                .preferRamps(user.isPreferRamps())
                .avoidUnevenSurface(user.isAvoidUnevenSurface())
                .avoidUnknownSegments(user.isAvoidUnknownSegments())
                .build();
    }
}
