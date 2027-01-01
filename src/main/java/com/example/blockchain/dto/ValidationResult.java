package com.example.blockchain.dto;

import java.util.List;

/**
 * 链完整性校验结果。
 */
public class ValidationResult {

    private boolean valid;
    private String message;
    private List<String> details;

    public ValidationResult() {
    }

    public static ValidationResult ok() {
        ValidationResult r = new ValidationResult();
        r.valid = true;
        r.message = "链完整性校验通过";
        r.details = List.of();
        return r;
    }

    public static ValidationResult fail(List<String> details) {
        ValidationResult r = new ValidationResult();
        r.valid = false;
        r.message = "链完整性校验失败，共 " + details.size() + " 处异常";
        r.details = details;
        return r;
    }

    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<String> getDetails() {
        return details;
    }

    public void setDetails(List<String> details) {
        this.details = details;
    }
}
