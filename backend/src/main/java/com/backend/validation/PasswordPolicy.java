package com.backend.validation;

import com.backend.exception.ApiException;
import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static void validate(String password, int minimumLength) {
        if (password == null || password.isBlank() || password.length() < minimumLength
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(400, "Нууц үг " + minimumLength
                    + "-аас доошгүй тэмдэгт, UTF-8 кодчиллоор 72 байтаас уртгүй байна.");
        }
    }
}
