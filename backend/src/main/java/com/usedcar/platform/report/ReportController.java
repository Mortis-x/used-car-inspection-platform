package com.usedcar.platform.report;

import com.usedcar.platform.auth.RequireRole;
import com.usedcar.platform.common.ApiResponse;
import com.usedcar.platform.report.dto.CorrectionRequest;
import com.usedcar.platform.report.dto.ReportBundle;
import com.usedcar.platform.report.dto.ReportDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;
    private final PdfReportService pdfReportService;
    private final BatchReportService batchReportService;

    public ReportController(ReportService reportService, PdfReportService pdfReportService,
                            BatchReportService batchReportService) {
        this.reportService = reportService;
        this.pdfReportService = pdfReportService;
        this.batchReportService = batchReportService;
    }

    @PostMapping("/orders/{orderId}/generate")
    @RequireRole({"INSPECTOR", "OPERATOR"})
    public ApiResponse<ReportBundle> generate(@PathVariable Long orderId,
                                              @RequestParam(required = false) String reason) {
        return ApiResponse.ok(reportService.generate(orderId, reason));
    }

    public record BatchRequest(@NotNull @Size(min = 1, max = 50) List<@NotNull @Positive Long> orderIds,
                               @Size(max = 500) String reason) {}

    @PostMapping("/orders/batch-generate")
    @RequireRole({"INSPECTOR", "OPERATOR"})
    public ApiResponse<List<BatchReportService.Result>> batchGenerate(@Valid @RequestBody BatchRequest request) {
        return ApiResponse.ok(batchReportService.generate(request.orderIds(), request.reason()));
    }

    @GetMapping("/market")
    public ApiResponse<List<com.usedcar.platform.report.dto.ReportMarketRow>> market(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String grade) {
        return ApiResponse.ok(reportService.market(keyword, grade));
    }

    @GetMapping("/{reportNo}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String reportNo) throws IOException {
        byte[] bytes = pdfReportService.render(reportNo);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=" + reportNo + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/{reportNo}")
    public ApiResponse<ReportDetail> detail(@PathVariable String reportNo) {
        return ApiResponse.ok(reportService.detail(reportNo));
    }

    @GetMapping
    public ApiResponse<List<InspectionReport>> list(@RequestParam Long orderId) {
        return ApiResponse.ok(reportService.listByOrder(orderId));
    }

    @PostMapping("/{reportNo}/corrections")
    @RequireRole({"INSPECTOR", "OPERATOR"})
    public ApiResponse<Long> submitCorrection(@PathVariable String reportNo,
                                              @Valid @RequestBody CorrectionRequest request) {
        return ApiResponse.ok(reportService.submitCorrection(reportNo, request));
    }
}
