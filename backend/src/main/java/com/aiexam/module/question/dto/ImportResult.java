package com.aiexam.module.question.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量导入结果（FR-01-04、AC-03）。
 * 导入前校验并预览：成功数、失败数与逐行错误原因。
 */
public class ImportResult {

    private int total;
    private int successCount;
    private int failCount;
    private List<RowError> errors = new ArrayList<>();

    public static class RowError {
        /** Excel 行号（从 1 开始，含表头） */
        private int row;
        private String reason;

        public RowError() {
        }

        public RowError(int row, String reason) {
            this.row = row;
            this.reason = reason;
        }

        public int getRow() {
            return row;
        }

        public void setRow(int row) {
            this.row = row;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(int successCount) {
        this.successCount = successCount;
    }

    public int getFailCount() {
        return failCount;
    }

    public void setFailCount(int failCount) {
        this.failCount = failCount;
    }

    public List<RowError> getErrors() {
        return errors;
    }

    public void setErrors(List<RowError> errors) {
        this.errors = errors;
    }
}
