package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.util.APIResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/customer-app")
public class CustomerSharedController {
    private final SharedOpsService ops;
    private final SchedulingService scheduling;
    private final CustomerNoticeService notices;
    private final StaffAvailabilityService staffAvailability;
    public CustomerSharedController(SharedOpsService ops, SchedulingService scheduling,
                                    CustomerNoticeService notices, StaffAvailabilityService staffAvailability) {
        this.ops = ops;
        this.scheduling = scheduling;
        this.notices = notices;
        this.staffAvailability = staffAvailability;
    }

    public record HoldWrite(Long storeId, String date, String time, Integer durationMinutes, Long serviceId, List<Long> addOnIds) {}
    public record WaitWrite(Long storeId, Long serviceId, String date, String time) {}
    public record NoticeChange(List<Long> ids, String status) {}

    @GetMapping("/hours")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<StoreHours.Window>> hours(@RequestParam Long storeId) {
        ops.requireCustomerStore(storeId);
        return APIResponse.success(scheduling.window(storeId), "Store hours");
    }

    @PostMapping("/holds")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<SchedulingService.Hold>> hold(@RequestBody HoldWrite body) {
        ops.requireCustomerStore(body.storeId());
        Integer duration = body.durationMinutes();
        if (body.serviceId() != null && body.addOnIds() != null && !body.addOnIds().isEmpty()) {
            duration = staffAvailability.paidMinutes(body.storeId(), body.serviceId(), body.addOnIds(),
                    staffAvailability.serviceMinutes(body.storeId(), body.serviceId()));
        }
        return APIResponse.success(scheduling.hold(body.storeId(), body.date(), body.time(), duration),
                "Slot held");
    }

    @PostMapping("/waitlist")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<SchedulingService.WaitlistEntry>> waitlist(@RequestBody WaitWrite body) {
        ops.requireCustomerStore(body.storeId());
        Long customerId = ops.linkedCustomer(body.storeId());
        return APIResponse.success(scheduling.joinWaitlist(body.storeId(), customerId, body.serviceId(),
                body.date(), body.time()), "Added to waitlist");
    }

    @GetMapping("/waitlist")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SchedulingService.WaitlistEntry>>> ownWaitlist() {
        return APIResponse.success(scheduling.ownWaitlist(), "Waitlist");
    }

    @GetMapping("/quotes")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<SharedOpsService.Quote>>> quotes() {
        return APIResponse.success(ops.customerQuotes(), "Quotes");
    }

    @PostMapping("/quotes/{id}/approve")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<SharedOpsService.Quote>> approveQuote(@PathVariable Long id) {
        return APIResponse.success(ops.approveQuote(id), "Quote approved");
    }

    @GetMapping("/job-cards")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SharedOpsService.JobCard>>> jobs() {
        return APIResponse.success(ops.customerJobs(), "Job cards");
    }

    @PostMapping("/job-cards/{id}/approve")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<SharedOpsService.JobCard>> approveJob(@PathVariable Long id) {
        return APIResponse.success(ops.approveJob(id), "Estimate approved");
    }

    @GetMapping("/notifications")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<CustomerNoticeService.Notice>>> notifications() {
        return APIResponse.success(notices.list(), "Notifications");
    }

    @PostMapping("/notifications")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<CustomerNoticeService.Notice>>> change(@RequestBody NoticeChange body) {
        return APIResponse.success(notices.mark(body.ids(), body.status()), "Notifications updated");
    }
}
