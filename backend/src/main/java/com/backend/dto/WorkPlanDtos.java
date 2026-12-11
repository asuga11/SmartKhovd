package com.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import java.time.LocalDateTime;
import java.util.List;

public class WorkPlanDtos {
    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class CreateReq {
        @NotBlank @Size(max = 200) private String title;
        @NotEmpty @Size(max = 30) private List<@NotNull @Valid CreateReqTask> tasks;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class CreateReqTask {
        @NotBlank @Size(max = 200) private String title;
        @Size(max = 2000) private String description;
        private Long departmentId;
        private Long assignedTo;
        private java.time.LocalDate dueDate;
        private Boolean isImportant;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private String title;
        private LocalDateTime createdAt;
        private List<JobDtos.Res> tasks;
    }
}
