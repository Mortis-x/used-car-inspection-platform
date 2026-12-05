package com.usedcar.platform.dispute.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDisputeRequest(
        @NotBlank(message = "报告编号不能为空") String reportNo,
        @NotBlank(message = "请填写争议事由") @Size(max = 200, message = "争议事由最多200字") String reason,
        String description
) {
}
