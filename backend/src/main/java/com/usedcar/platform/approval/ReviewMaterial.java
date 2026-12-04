package com.usedcar.platform.approval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.inspection.InspectionItem;
import com.usedcar.platform.report.dto.CorrectionRequest.ItemChange;

import java.util.List;

/** 审批时沿用申请时的原始记录；兼容早期只保存更正项数组的任务。 */
public record ReviewMaterial(List<InspectionItem> items, List<Long> attachmentIds, List<ItemChange> changes) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public String encode() {
        try {
            return JSON.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new BizException("审批材料保存失败");
        }
    }

    public static ReviewMaterial read(String payload) {
        if (payload == null || payload.isBlank()) return new ReviewMaterial(null, null, List.of());
        try {
            if (payload.stripLeading().startsWith("[")) {
                return new ReviewMaterial(null, null, JSON.readValue(payload, new TypeReference<List<ItemChange>>() {}));
            }
            return JSON.readValue(payload, ReviewMaterial.class);
        } catch (JsonProcessingException e) {
            throw new BizException("审批材料读取失败");
        }
    }
}
