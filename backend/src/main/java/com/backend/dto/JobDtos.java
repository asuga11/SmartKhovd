package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;
import jakarta.validation.Valid;
import java.util.List;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class JobDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CreateReq {
        @NotBlank @Size(max = 200) private String title;
        @Size(max = 2000) private String description;
        private Long requestId;
        private Long departmentId;
        private Long assignedTo;
        private Boolean isPublic;
        private LocalDate dueDate;
        private Boolean isImportant;
    }

    public record BulkCreateReq(
            @NotNull @Valid CreateReq job,
            @Size(max = 500) List<@NotNull @Positive Long> assignedUserIds,
            @Size(max = 100) List<@NotNull @Positive Long> assignedDepartmentIds
    ) {}

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UpdateStatusReq {
        @NotBlank private String status;
        private String note;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AssignReq {
        @NotNull @Positive private Long assignedTo;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CancelReq {
        @NotBlank @Size(max = 1000) private String reason;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class CommentReq {
        @NotBlank @Size(max = 2000) private String comment;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private Long requestId;
        private String jobCode;
        private String title;
        private String description;
        private String status;
        private Boolean isConfirmed;
        private Boolean isPublic;
        private LocalDate dueDate;
        private LocalDateTime acceptedAt;
        private LocalDateTime confirmedAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private Long createdById;
        private String createdByName;
        private Long assignedToId;
        private String assignedToName;
        private Long confirmedById;
        private String confirmedByName;
        private Long departmentId;
        private String departmentCode;
        private String departmentName;
        private Long workPlanId;
        private Boolean isImportant;
    }
}
