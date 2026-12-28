package com.autoops.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDTOs {
    public record RegisterRequest(
            @NotBlank @Size(max = 150) String username,
            @NotBlank @Size(min = 12, max = 72) String password,
            @Size(max = 64) String invitationCode) {}

    public record LoginRequest(
            @NotBlank @Size(max = 150) String username,
            @NotBlank @Size(max = 72) String password) {}

    public record AccessResponse(String accessToken, String username) {}
}
