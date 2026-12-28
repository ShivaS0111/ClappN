package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.util.APIResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/shared")
public class SharedOpsController {
    private final SharedOpsService ops;
    private final SchedulingService scheduling;
    private final StaffAvailabilityService staff;
    private final StaffPricingService pricing;

    public SharedOpsController(SharedOpsService ops, SchedulingService scheduling, StaffAvailabilityService staff,
                               StaffPricingService pricing) {
        this.ops = ops;
        this.scheduling = scheduling;
        this.staff = staff;
        this.pricing = pricing;
    }

    public record SerialWrite(Long storeProductId, String serialCode, String reservedUntil, Long targetStoreId) {}
    public record QuoteWrite(Long customerId, String expiresOn, BigDecimal depositAmount, String notes,
                             List<SharedOpsService.QuoteLine> lines, String kind, BigDecimal amount) {}
    public record JobWrite(Long customerId, Long bookingId, String title, String intakeNote,
                           BigDecimal estimateAmount, String status, String handoverNote) {}
    public record WaitlistWrite(Long customerId, Long serviceId, String date, String time) {}
    public record ShiftWrite(Long membershipId, Integer weekday, String start, String end) {}
    public record LeaveWrite(Long membershipId, String date, String reason) {}
    public record EligibilityWrite(Long membershipId, List<Long> serviceIds) {}
    public record StaffPriceWrite(Long membershipId, Long storeServiceId, java.math.BigDecimal price) {}

    @GetMapping("/stores/{storeId}/hours")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<StoreHours.Window>> hours(@PathVariable Long storeId) {
        scheduling.holds(storeId);
        return APIResponse.success(scheduling.window(storeId), "Store hours window");
    }

    @GetMapping("/stores/{storeId}/holds")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SchedulingService.Hold>>> holds(@PathVariable Long storeId) {
        return APIResponse.success(scheduling.holds(storeId), "Slot holds");
    }

    @GetMapping("/stores/{storeId}/waitlist")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SchedulingService.WaitlistEntry>>> waitlist(@PathVariable Long storeId) {
        return APIResponse.success(scheduling.waitlist(storeId), "Waitlist");
    }

    @PostMapping("/stores/{storeId}/waitlist/{id}/offer")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<SchedulingService.WaitlistEntry>> offer(@PathVariable Long storeId, @PathVariable Long id) {
        return APIResponse.success(scheduling.offer(storeId, id), "Waitlist offered");
    }

    @GetMapping("/stores/{storeId}/rota")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<StaffAvailabilityService.Rota>> rota(@PathVariable Long storeId) {
        return APIResponse.success(staff.rota(storeId), "Staff rota");
    }

    @PostMapping("/stores/{storeId}/shifts")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<StaffAvailabilityService.Shift>> saveShift(
            @PathVariable Long storeId, @RequestBody ShiftWrite body) {
        return APIResponse.success(staff.saveShift(storeId, body.membershipId(), body.weekday(), body.start(), body.end()),
                "Shift saved");
    }

    @DeleteMapping("/stores/{storeId}/shifts/{id}")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<Void>> deleteShift(@PathVariable Long storeId, @PathVariable Long id) {
        staff.deleteShift(storeId, id);
        return APIResponse.success(null, "Shift removed");
    }

    @PostMapping("/stores/{storeId}/leave")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<StaffAvailabilityService.Leave>> saveLeave(
            @PathVariable Long storeId, @RequestBody LeaveWrite body) {
        return APIResponse.success(staff.saveLeave(storeId, body.membershipId(), body.date(), body.reason()), "Leave saved");
    }

    @DeleteMapping("/stores/{storeId}/leave/{id}")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<Void>> deleteLeave(@PathVariable Long storeId, @PathVariable Long id) {
        staff.deleteLeave(storeId, id);
        return APIResponse.success(null, "Leave removed");
    }

    @PostMapping("/stores/{storeId}/eligibility")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<List<StaffAvailabilityService.Eligibility>>> saveEligibility(
            @PathVariable Long storeId, @RequestBody EligibilityWrite body) {
        return APIResponse.success(staff.saveEligibility(storeId, body.membershipId(), body.serviceIds()), "Eligibility saved");
    }

    public record AddOnWrite(long parentId, long extraId, java.math.BigDecimal price, boolean remove) {}

    @GetMapping("/stores/{storeId}/add-ons")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<StaffAvailabilityService.AddOn>>> addOns(@PathVariable Long storeId) {
        return APIResponse.success(staff.storeAddOns(storeId), "Service add-ons");
    }

    @PostMapping("/stores/{storeId}/add-ons")
    @RequirePermission("pricing.update")
    public ResponseEntity<APIResponse<List<StaffAvailabilityService.AddOn>>> saveAddOn(
            @PathVariable Long storeId, @RequestBody AddOnWrite body) {
        return APIResponse.success(staff.saveAddOn(storeId, body.parentId(), body.extraId(), body.price(), body.remove()), "Add-ons saved");
    }

    @GetMapping("/stores/{storeId}/staff-prices")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<StaffPricingService.Pricing>> staffPrices(@PathVariable Long storeId) {
        return APIResponse.success(pricing.pricing(storeId), "Professional prices");
    }

    @PostMapping("/stores/{storeId}/staff-prices")
    @RequirePermission("pricing.update")
    public ResponseEntity<APIResponse<List<StaffAvailabilityService.ServicePrice>>> saveStaffPrice(
            @PathVariable Long storeId, @RequestBody StaffPriceWrite body) {
        return APIResponse.success(staff.savePrice(storeId, body.membershipId(), body.storeServiceId(), body.price()),
                "Professional price saved");
    }

    @GetMapping("/stores/{storeId}/serials")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<List<SharedOpsService.SerialItem>>> serials(@PathVariable Long storeId) {
        return APIResponse.success(ops.serials(storeId), "Serialized items");
    }

    @PostMapping("/stores/{storeId}/serials")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<SharedOpsService.SerialItem>> register(
            @PathVariable Long storeId, @RequestBody SerialWrite body) {
        return APIResponse.success(ops.registerSerial(storeId, body.storeProductId(), body.serialCode()), "Serial registered");
    }

    @GetMapping("/stores/{storeId}/serials/lookup")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<SharedOpsService.SerialItem>> lookup(
            @PathVariable Long storeId, @RequestParam String code) {
        return APIResponse.success(ops.lookupSerial(storeId, code), "Serial found");
    }

    @PostMapping("/stores/{storeId}/serials/{id}/reserve")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<SharedOpsService.SerialItem>> reserve(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody(required = false) SerialWrite body) {
        return APIResponse.success(ops.reserveSerial(storeId, id, body == null ? null : body.reservedUntil()), "Serial reserved");
    }

    @PostMapping("/stores/{storeId}/serials/{id}/sell")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<SharedOpsService.SerialItem>> sell(@PathVariable Long storeId, @PathVariable Long id) {
        return APIResponse.success(ops.sellSerial(storeId, id), "Serial sold");
    }

    @PostMapping("/stores/{storeId}/serials/{id}/transfer")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<SharedOpsService.SerialItem>> transfer(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody SerialWrite body) {
        return APIResponse.success(ops.transferSerial(storeId, id, body.targetStoreId()), "Serial transferred");
    }

    @GetMapping("/stores/{storeId}/serials/{id}/history")
    @RequirePermission("inventory.adjust")
    public ResponseEntity<APIResponse<List<SharedOpsService.SerialEvent>>> history(
            @PathVariable Long storeId, @PathVariable Long id) {
        return APIResponse.success(ops.serialHistory(storeId, id), "Serial history");
    }

    @GetMapping("/stores/{storeId}/quotes")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<SharedOpsService.Quote>>> quotes(@PathVariable Long storeId) {
        return APIResponse.success(ops.quotes(storeId), "Quotes");
    }

    @PostMapping("/stores/{storeId}/quotes")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<SharedOpsService.Quote>> createQuote(
            @PathVariable Long storeId, @RequestBody QuoteWrite body) {
        return APIResponse.success(ops.createQuote(storeId, body.customerId(), body.expiresOn(),
                body.depositAmount(), body.notes(), body.lines()), "Quote created");
    }

    @PostMapping("/stores/{storeId}/quotes/{id}/version")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<SharedOpsService.Quote>> versionQuote(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody QuoteWrite body) {
        return APIResponse.success(ops.versionQuote(storeId, id, body.expiresOn(),
                body.depositAmount(), body.notes(), body.lines()), "Quote versioned");
    }

    @PostMapping("/stores/{storeId}/quotes/{id}/send")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<SharedOpsService.Quote>> sendQuote(@PathVariable Long storeId, @PathVariable Long id) {
        return APIResponse.success(ops.sendQuote(storeId, id), "Quote sent");
    }

    @PostMapping("/stores/{storeId}/quotes/{id}/pay")
    @RequirePermission("payment.create")
    public ResponseEntity<APIResponse<SharedOpsService.Quote>> payQuote(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody QuoteWrite body) {
        return APIResponse.success(ops.payQuote(storeId, id, body.kind(), body.amount()), "Quote cash recorded");
    }

    @GetMapping("/stores/{storeId}/job-cards")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SharedOpsService.JobCard>>> jobs(@PathVariable Long storeId) {
        return APIResponse.success(ops.jobs(storeId), "Job cards");
    }

    @PostMapping("/stores/{storeId}/job-cards")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<SharedOpsService.JobCard>> intake(
            @PathVariable Long storeId, @RequestBody JobWrite body) {
        return APIResponse.success(ops.intake(storeId, body.customerId(), body.bookingId(),
                body.title(), body.intakeNote()), "Job card opened");
    }

    @PostMapping("/stores/{storeId}/job-cards/{id}/estimate")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<SharedOpsService.JobCard>> estimate(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody JobWrite body) {
        return APIResponse.success(ops.estimate(storeId, id, body.estimateAmount()), "Estimate saved");
    }

    @PutMapping("/stores/{storeId}/job-cards/{id}")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<SharedOpsService.JobCard>> updateJob(
            @PathVariable Long storeId, @PathVariable Long id, @RequestBody JobWrite body) {
        return APIResponse.success(ops.updateJob(storeId, id, body.status(), body.handoverNote()), "Job card updated");
    }

    @GetMapping("/stores/{storeId}/job-cards/{id}/history")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<SharedOpsService.JobEvent>>> jobHistory(
            @PathVariable Long storeId, @PathVariable Long id) {
        return APIResponse.success(ops.jobHistory(storeId, id), "Job history");
    }

    @GetMapping("/businesses/{businessId}/branch-report")
    @RequirePermission("store.metrics")
    public ResponseEntity<APIResponse<List<SharedOpsService.BranchRow>>> branchReport(@PathVariable Long businessId) {
        return APIResponse.success(ops.branchReport(businessId), "Branch report");
    }
}
