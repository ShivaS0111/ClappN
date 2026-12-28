package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.util.APIResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/offering-insights")
public class OfferingInsightsController {
    private final OfferingInsightsService insights;

    public OfferingInsightsController(OfferingInsightsService insights) {
        this.insights = insights;
    }

    @GetMapping("/products")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<OfferingInsights>> products(
            @RequestParam(required = false) List<Long> storeIds, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) String today) {
        return APIResponse.success(insights.insights(OfferingInsightsService.Kind.PRODUCT, storeIds, from, to, today),
                "Store product insights");
    }

    @GetMapping("/services")
    @RequirePermission("store_service.read")
    public ResponseEntity<APIResponse<OfferingInsights>> services(
            @RequestParam(required = false) List<Long> storeIds, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) String today) {
        return APIResponse.success(insights.insights(OfferingInsightsService.Kind.SERVICE, storeIds, from, to, today),
                "Store service insights");
    }
}
