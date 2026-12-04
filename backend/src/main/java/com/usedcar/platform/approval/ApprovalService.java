package com.usedcar.platform.approval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.usedcar.platform.approval.dto.ApprovalRow;
import com.usedcar.platform.attachment.AttachmentService;
import com.usedcar.platform.attachment.dto.AttachmentView;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.evidence.FullReportSnapshot;
import com.usedcar.platform.inspection.InspectionItem;
import com.usedcar.platform.inspection.InspectionItemMapper;
import com.usedcar.platform.report.InspectionReport;
import com.usedcar.platform.report.InspectionReportMapper;
import com.usedcar.platform.report.ReportEstimate;
import com.usedcar.platform.report.dto.CorrectionRequest.ItemChange;
import com.usedcar.platform.scoring.ScoringEngine;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ApprovalService {
    private final ApprovalTaskMapper tasks;
    private final InspectionReportMapper reports;
    private final InspectionItemMapper items;
    private final AttachmentService attachments;

    public ApprovalService(ApprovalTaskMapper tasks, InspectionReportMapper reports,
                           InspectionItemMapper items, AttachmentService attachments) {
        this.tasks = tasks;
        this.reports = reports;
        this.items = items;
        this.attachments = attachments;
    }

    public List<ApprovalRow> list(String status) {
        return tasks.selectRows(status, null);
    }

    public record Detail(ApprovalRow task, List<InspectionItem> items, List<ItemChange> changes,
                         ReportEstimate proposed, List<AttachmentView> attachments) {}

    @Transactional(readOnly = true)
    public Detail detail(Long id) {
        ApprovalTask task = tasks.selectById(id);
        if (task == null) throw new BizException(404, "审批任务不存在");
        ApprovalRow row = tasks.selectRows(null, id).stream().findFirst()
                .orElseThrow(() -> new BizException("审批任务缺少关联检测单"));
        ReviewMaterial material = ReviewMaterial.read(task.getPayload());
        List<InspectionItem> baseline = material.items() == null ? legacyItems(task) : material.items();
        List<AttachmentView> photos = attachments.list(task.getOrderId()).stream()
                .filter(a -> material.attachmentIds() != null ? material.attachmentIds().contains(a.id())
                        : a.createdAt() != null && !a.createdAt().isAfter(task.getApplyTime()))
                .toList();
        return new Detail(row, baseline, material.changes(), preview(baseline, material.changes()), photos);
    }

    private List<InspectionItem> legacyItems(ApprovalTask task) {
        if ("PENDING".equals(task.getStatus())) {
            return items.selectList(Wrappers.<InspectionItem>lambdaQuery()
                    .eq(InspectionItem::getOrderId, task.getOrderId())
                    .orderByAsc(InspectionItem::getSort).orderByAsc(InspectionItem::getId));
        }
        InspectionReport report = reports.selectById(task.getBizId());
        if (report != null && report.getCanonicalJson() != null) {
            var snapshot = FullReportSnapshot.read(report.getCanonicalJson());
            if (snapshot.has("items")) return FullReportSnapshot.archivedItems(snapshot);
        }
        return List.of();
    }

    private ReportEstimate preview(List<InspectionItem> baseline, List<ItemChange> changes) {
        if (baseline.isEmpty() || changes.isEmpty()) return null;
        Map<Long, InspectionItem> projected = new LinkedHashMap<>();
        for (InspectionItem item : baseline) {
            InspectionItem copy = new InspectionItem();
            BeanUtils.copyProperties(item, copy);
            projected.put(item.getId(), copy);
        }
        for (ItemChange change : changes) {
            InspectionItem item = projected.get(change.itemId());
            if (item == null) return null;
            if (change.score() != null) item.setScore(change.score());
        }
        var score = ScoringEngine.score(new ArrayList<>(projected.values()));
        return ReportEstimate.calculate(score.totalScore(), score.grade());
    }
}
