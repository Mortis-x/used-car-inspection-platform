package com.usedcar.platform.report;

import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.UserPrincipal;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.report.dto.ReportBundle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
public class BatchReportService {

    private static final Logger log = LoggerFactory.getLogger(BatchReportService.class);

    private final ReportService reportService;
    private final ExecutorService executor;

    public BatchReportService(ReportService reportService, @Qualifier("reportExecutor") ExecutorService executor) {
        this.reportService = reportService;
        this.executor = executor;
    }

    public record Result(Long orderId, ReportBundle report, String error) {}

    public List<Result> generate(List<Long> orderIds, String reason) {
        UserPrincipal principal = AuthContext.require();
        var tasks = orderIds.stream().distinct()
                .map(id -> CompletableFuture.supplyAsync(() -> generateOne(id, reason, principal), executor))
                .toList();
        return tasks.stream().map(CompletableFuture::join).toList();
    }

    private Result generateOne(Long orderId, String reason, UserPrincipal principal) {
        AuthContext.set(principal);
        try {
            return new Result(orderId, reportService.generate(orderId, reason), null);
        } catch (BizException e) {
            return new Result(orderId, null, e.getMessage());
        } catch (RuntimeException e) {
            log.error("批量生成报告失败，检测单 ID {}", orderId, e);
            return new Result(orderId, null, "生成失败，请稍后重试");
        } finally {
            AuthContext.clear();
        }
    }
}
