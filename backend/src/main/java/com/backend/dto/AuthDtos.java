package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.*;

public class AuthDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class LoginReq {
        @NotBlank @Size(max = 100) private String username;
        @NotBlank private String password;
        private String area;

        public LoginReq(String username, String password) { this.username = username; this.password = password; }
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class RegisterReq {
        @NotBlank @Size(max = 150) private String fullName;
        @NotBlank @Email @Size(max = 100) private String email;
        @NotBlank @Size(min = 8, max = 72) private String password;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class LoginRes {
        private String accessToken;
        private String refreshToken;
        private UserInfo user;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UserInfo {
        private Long id;
        private String username;
        private String fullName;
        private String role;
        private String email;
        private String phone;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class RefreshReq {
        @NotBlank private String refreshToken;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class ChangePasswordReq {
        @NotBlank @Size(max = 72) private String currentPassword;
        @NotBlank @Size(min = 8, max = 72) private String newPassword;
    }
}
