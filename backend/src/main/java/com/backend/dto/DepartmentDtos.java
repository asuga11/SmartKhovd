package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

public class DepartmentDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Req {
        @NotBlank @Size(max = 50) private String code;
        @NotBlank @Size(max = 150) private String name;
        @Size(max = 2000) private String description;
        private Boolean isActive;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private String code;
        private String name;
        private String description;
        private Boolean isActive;
    }
}
