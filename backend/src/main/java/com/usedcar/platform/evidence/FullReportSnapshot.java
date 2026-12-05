package com.usedcar.platform.evidence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.inspection.InspectionItem;
import com.usedcar.platform.report.InspectionReport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/** v2 includes the report's source fields. Column lists and row order are part of the signed format. */
@Component
public class FullReportSnapshot {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final JdbcTemplate jdbc;

    public FullReportSnapshot(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static JsonNode read(String json) {
        try {
            return JSON.readTree(json);
        } catch (JsonProcessingException e) {
            throw new BizException("存证快照格式异常");
        }
    }

    public static List<InspectionItem> archivedItems(JsonNode snapshot) {
        return JSON.convertValue(snapshot.required("items"), new TypeReference<List<InspectionItem>>() {});
    }

    public String capture(InspectionReport report, String summary, JsonNode archivedItems) {
        ObjectNode root = (ObjectNode) read(summary);
        root.put("schemaVersion", 2);
        root.set("report", JSON.valueToTree(jdbc.queryForMap("""
                select id, report_no, order_id, vehicle_id, version, total_score, grade, price_low, price_high,
                       pdf_path, created_by, cast(created_at as char) as created_at
                  from inspection_report where id = ?
                """, report.getId())));
        root.set("vehicle", JSON.valueToTree(jdbc.queryForMap("""
                select id, vin, plate_no, brand, model, color, cast(first_reg_date as char) as first_reg_date,
                       mileage, transfer_count from vehicle where id = ?
                """, report.getVehicleId())));
        root.set("order", JSON.valueToTree(jdbc.queryForList("""
                select id, order_no, vehicle_id, template_id, inspector_id, dealer_id from inspection_order where id = ?
                """, report.getOrderId())));
        root.set("items", archivedItems != null ? archivedItems : JSON.valueToTree(jdbc.queryForList("""
                select id, order_id as orderId, template_item_id as templateItemId, category,
                       item_code as itemCode, item_name as itemName, weight, score,
                       defect_level as defectLevel, defect_deduct as defectDeduct, remark, sort
                  from inspection_item where order_id = ? order by sort, id
                """, report.getOrderId())));
        root.set("attachments", JSON.valueToTree(jdbc.queryForList("""
                select id, order_id, item_id, file_name, origin_path, thumb_path, origin_hash, object_hash,
                       content_type, file_size, status, cast(created_at as char) as created_at
                  from attachment where order_id = ? order by id
                """, report.getOrderId())));
        return root.toString();
    }

    public String issue(InspectionReport report, String summary) {
        String json = capture(report, summary, null);
        for (JsonNode file : read(json).required("attachments")) {
            if (List.of("PENDING", "PROCESSING").contains(file.required("status").asText())) {
                throw new BizException("检测附件仍在处理，请完成后复核");
            }
        }
        return json;
    }
}
