package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.util.APIResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping
    @RequirePermission("store.metrics")
    public ResponseEntity<APIResponse<AnalyticsReport>> report(
            @RequestParam(required = false) Long businessId, @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(required = false) String granularity, @RequestParam(required = false) String currency) {
        return APIResponse.success(analytics.report(businessId, storeId, from, to, granularity, currency), "Analytics report");
    }

    @GetMapping("/pdf")
    @RequirePermission("store.metrics")
    public ResponseEntity<byte[]> pdf(
            @RequestParam(required = false) Long businessId, @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(required = false) String granularity, @RequestParam(required = false) String currency) {
        AnalyticsReport report = analytics.report(businessId, storeId, from, to, granularity, currency);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=analytics-" + report.to() + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(AnalyticsPdf.render(report));
    }
}
