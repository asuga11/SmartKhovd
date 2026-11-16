package com.backend.dto;
import lombok.*;
import java.time.LocalDateTime;

public class LogDtos {
    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class Res {
        private Long id;
        private String logType;
        private Long jobId;
        private String jobCode;
        private String action;
        private String oldValue;
        private String newValue;
        private String comment;
        private Long userId;
        private String userName;
        private LocalDateTime createdAt;
    }
}