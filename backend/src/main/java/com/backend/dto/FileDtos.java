package com.backend.dto;
import lombok.*;
import java.time.LocalDateTime;

public class FileDtos {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private Long jobId;
        private Long requestId;
        private String fileCategory;
        private String originalFileName;
        private String fileExtension;
        private String mimeType;
        private Long fileSize;
        private String fileUrl;
        private String uploadedByName;
        private LocalDateTime createdAt;
    }
}