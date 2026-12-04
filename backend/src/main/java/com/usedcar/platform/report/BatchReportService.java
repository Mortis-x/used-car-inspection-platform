package com.usedcar.platform.report;

import com.usedcar.platform.auth.AuthContext;
import com.usedcar.platform.auth.UserPrincipal;
import com.usedcar.platform.common.BizException;
import com.usedcar.platform.report.dto.ReportBundle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;

@Service
public class BatchReportService {
    private static final Logger log = LoggerFactory.getLogger(BatchReportService.class);
    private final ForkJoinPool reportPool;
    private final ReportService reports;

    public BatchReportService(ForkJoinPool reportPool, ReportService reports) {
        this.reportPool = reportPool;
        this.reports = reports;
    }

    public record Result(long orderId, ReportBundle report, String error) {}

    public List<Result> generate(List<Long> ids) {
        UserPrincipal user = AuthContext.require();
        var tasks = ids.stream().distinct().map(id -> CompletableFuture.supplyAsync(() -> {
            AuthContext.set(user);
            try {
                return new Result(id, reports.generate(id, "批量生成报告，提交复核"), null);
            } catch (BizException e) {
                return new Result(id, null, e.getMessage());
            } catch (RuntimeException e) {
                log.error("批量出报告失败 orderId={}", id, e);
                return new Result(id, null, "生成失败，请刷新后重试");
            } finally {
                AuthContext.clear();
            }
        }, reportPool)).toList();
        return tasks.stream().map(CompletableFuture::join).toList();
    }
}
