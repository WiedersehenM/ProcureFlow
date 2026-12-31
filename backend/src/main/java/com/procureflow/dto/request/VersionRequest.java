package com.procureflow.dto.request;

import jakarta.validation.constraints.NotNull;

public record VersionRequest(@NotNull(message = "缺少版本号") Integer version) {
}
