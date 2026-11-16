package com.backend.dto;

import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDate;
import java.util.List;

public class UserDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CreateReq {
        @NotBlank @Size(max = 100) private String username;
        @NotBlank @Size(min = 8, max = 72) private String password;
        @Size(max = 150) private String fullName;
        @Email @Size(max = 150) private String email;
        @Size(max = 30) private String phone;
        @NotBlank private String role;
        @NotEmpty private List<@NotNull @Positive Long> workspaceIds;
        @FutureOrPresent private LocalDate membershipExpiresAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UpdateReq {
        @Size(max = 100) private String username;
        @Size(max = 150) private String fullName;
        @Email @Size(max = 150) private String email;
        @Size(max = 30) private String phone;
        private String role;
        private Boolean isActive;
        @Size(max = 72) private String password;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private String username;
        private String fullName;
        private String email;
        private String phone;
        private String role;
        private List<String> workspaceNames;
        private Boolean isActive;
    }
}
