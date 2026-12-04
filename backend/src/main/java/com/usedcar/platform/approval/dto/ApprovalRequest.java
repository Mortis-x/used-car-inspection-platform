package com.usedcar.platform.approval.dto;

import jakarta.validation.constraints.Size;

public record ApprovalRequest(@Size(max = 500, message = "审批意见最多 500 字") String opinion) {
}
