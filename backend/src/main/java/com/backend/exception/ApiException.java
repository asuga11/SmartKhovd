package com.backend.exception;
import lombok.Getter;
@Getter
public class ApiException extends RuntimeException {
    private final int status;
    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }
    public ApiException(String message) { this(400, message); }
}