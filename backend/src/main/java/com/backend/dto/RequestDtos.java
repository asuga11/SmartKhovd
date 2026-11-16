package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import java.time.LocalDateTime;
import java.util.List;

public class RequestDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AcceptReq {
        @jakarta.validation.constraints.Positive private Long assignedTo;
        private java.time.LocalDate dueDate;
        @Size(max = 2000) private String jobDescription;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CreateReq {
        @NotBlank @Size(max = 200) private String title;
        @Size(max = 2000) private String description;
        private Long departmentId;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CommentReq {
        @NotBlank @Size(max = 2000) private String comment;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private String requestCode;
        private String title;
        private String description;
        private String status;
        private Long requestedById;
        private String requestedByName;
        private Long acceptedById;
        private String acceptedByName;
        private Long departmentId;
        private String departmentName;
        private LocalDateTime acceptedAt;
        private LocalDateTime createdAt;
        private List<FileDtos.Res> attachments;
        private List<String> comments;
        private JobDtos.Res linkedJob;
    }
}
