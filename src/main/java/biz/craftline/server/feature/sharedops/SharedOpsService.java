package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.SecurityContextService;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SharedOpsService {
    private static final Set<String> JOB_STATUSES = Set.of(
            "INTAKE", "ESTIMATED", "APPROVED", "IN_PROGRESS", "READY", "HANDED_OVER", "CANCELLED");
    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;
    private final CustomerNoticeService notices;

    public SharedOpsService(NamedParameterJdbcTemplate db, SecurityContextService security,
                            CustomerNoticeService notices) {
        this.db = db;
        this.security = security;
        this.notices = notices;
    }

    public record SerialItem(long id, long storeId, long storeProductId, String serialCode, String status, String reservedUntil) {}
    public record SerialEvent(long id, long storeId, String eventName, String detail, String createdAt) {}
    public record QuoteLine(String description, int quantity, BigDecimal unitPrice) {}
    public record Quote(long id, long storeId, Long customerId, String quoteNumber, int versionNo, String status,
                        String expiresOn, BigDecimal totalAmount, BigDecimal depositAmount, BigDecimal paidAmount,
                        BigDecimal balanceAmount, String notes, List<QuoteLine> lines) {}
    public record JobCard(long id, long storeId, Long customerId, Long bookingId, String title, String intakeNote,
                          BigDecimal estimateAmount, String status, boolean customerApproved, String handoverNote) {}
    public record JobEvent(long id, String status, String detail, String createdAt) {}
    public record BranchRow(long storeId, String storeName, int orders, BigDecimal sales, int bookings, int openJobs, int quotes) {}

    public List<SerialItem> serials(Long storeId) {
        staffStore(storeId);
        return db.query("""
                SELECT id,store_id,store_product_id,serial_code,status,reserved_until
                FROM serialized_item WHERE store_id=:store ORDER BY id DESC
                """, Map.of("store", storeId), this::serialRow);
    }

    @Transactional
    public SerialItem registerSerial(Long storeId, Long storeProductId, String serialCode) {
        staffStore(storeId);
        if (serialCode == null || serialCode.isBlank()) throw new IllegalArgumentException("Serial code is required");
        Long businessId = businessId(storeId);
        Integer offer = db.queryForObject(
                "SELECT COUNT(*) FROM store_offered_product WHERE id=:id AND store_id=:store",
                Map.of("id", storeProductId, "store", storeId), Integer.class);
        if (offer == null || offer == 0) throw new IllegalArgumentException("Store product not found");
        long id = insert("""
                INSERT INTO serialized_item (business_id,store_id,store_product_id,serial_code,status)
                VALUES (:business,:store,:product,:code,'AVAILABLE')
                """, new MapSqlParameterSource("business", businessId).addValue("store", storeId)
                .addValue("product", storeProductId).addValue("code", serialCode.trim()));
        event(id, storeId, "REGISTERED", serialCode.trim());
        return serial(id);
    }

    @Transactional
    public SerialItem reserveSerial(Long storeId, Long id, String until) {
        staffStore(storeId);
        var item = requireSerial(storeId, id);
        if (!"AVAILABLE".equals(item.status())) throw new IllegalArgumentException("Serial is not available");
        LocalDateTime reservedUntil = until == null || until.isBlank()
                ? LocalDateTime.now().plusHours(24) : LocalDateTime.parse(until);
        db.update("UPDATE serialized_item SET status='RESERVED', reserved_until=:until WHERE id=:id",
                Map.of("until", reservedUntil, "id", id));
        event(id, storeId, "RESERVED", reservedUntil.toString());
        return serial(id);
    }

    @Transactional
    public SerialItem sellSerial(Long storeId, Long id) {
        staffStore(storeId);
        var item = requireSerial(storeId, id);
        if (!Set.of("AVAILABLE", "RESERVED").contains(item.status())) {
            throw new IllegalArgumentException("Serial cannot be sold");
        }
        db.update("UPDATE serialized_item SET status='SOLD', reserved_until=NULL WHERE id=:id", Map.of("id", id));
        event(id, storeId, "SOLD", item.serialCode());
        return serial(id);
    }

    @Transactional
    public SerialItem transferSerial(Long storeId, Long id, Long targetStoreId) {
        staffStore(storeId);
        if (targetStoreId == null || targetStoreId.equals(storeId)) {
            throw new IllegalArgumentException("Choose another store in this business");
        }
        security.validateStoreAccess(targetStoreId);
        var item = requireSerial(storeId, id);
        if (!"AVAILABLE".equals(item.status())) throw new IllegalArgumentException("Only available serials can move");
        if (!businessId(storeId).equals(businessId(targetStoreId))) {
            throw new IllegalArgumentException("Transfer stays inside the same business");
        }
        Long targetProduct = db.query("""
                SELECT id FROM store_offered_product
                WHERE store_id=:store AND business_product_id=(
                  SELECT business_product_id FROM store_offered_product WHERE id=:product)
                LIMIT 1
                """, Map.of("store", targetStoreId, "product", item.storeProductId()),
                rs -> rs.next() ? rs.getLong(1) : null);
        if (targetProduct == null) throw new IllegalArgumentException("Target store does not offer this product");
        db.update("UPDATE serialized_item SET store_id=:store, store_product_id=:product WHERE id=:id",
                Map.of("store", targetStoreId, "product", targetProduct, "id", id));
        event(id, storeId, "TRANSFERRED_OUT", "To store " + targetStoreId);
        event(id, targetStoreId, "TRANSFERRED_IN", "From store " + storeId);
        return serial(id);
    }

    public List<SerialEvent> serialHistory(Long storeId, Long id) {
        staffStore(storeId);
        requireVisibleSerial(storeId, id);
        return db.query("""
                SELECT id,store_id,event_name,detail,created_at FROM serialized_item_event
                WHERE item_id=:id ORDER BY id
                """, Map.of("id", id), (r, i) -> new SerialEvent(r.getLong("id"), r.getLong("store_id"),
                r.getString("event_name"), r.getString("detail"), r.getTimestamp("created_at").toLocalDateTime().toString()));
    }

    public SerialItem lookupSerial(Long storeId, String code) {
        staffStore(storeId);
        var item = db.query("""
                SELECT id,store_id,store_product_id,serial_code,status,reserved_until
                FROM serialized_item WHERE business_id=:business AND serial_code=:code
                """, Map.of("business", businessId(storeId), "code", code), rs -> rs.next() ? serialRow(rs, 0) : null);
        if (item == null) throw new IllegalArgumentException("Serial not found");
        return item;
    }

    public List<Quote> quotes(Long storeId) {
        staffStore(storeId);
        expireQuotes();
        return db.query("SELECT id FROM sales_quote WHERE store_id=:store ORDER BY id DESC",
                Map.of("store", storeId), (r, i) -> quote(r.getLong(1)));
    }

    public List<Quote> customerQuotes() {
        expireQuotes();
        List<Long> customers = ownCustomerIds();
        if (customers.isEmpty()) return List.of();
        return db.query("""
                SELECT id FROM sales_quote WHERE customer_id IN (:customers) AND status<>'DRAFT' ORDER BY id DESC
                """, Map.of("customers", customers), (r, i) -> quote(r.getLong(1)));
    }

    @Transactional
    public Quote createQuote(Long storeId, Long customerId, String expiresOn, BigDecimal deposit,
                             String notes, List<QuoteLine> lines) {
        staffStore(storeId);
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("Add at least one quote line");
        BigDecimal total = BigDecimal.ZERO;
        for (var line : lines) {
            if (line.description() == null || line.description().isBlank() || line.quantity() < 1 || line.unitPrice() == null) {
                throw new IllegalArgumentException("Each line needs a description, quantity and price");
            }
            total = total.add(line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }
        String number = "Q-" + storeId + "-" + nextQuoteNumber(storeId);
        LocalDate expiry = expiresOn == null || expiresOn.isBlank() ? LocalDate.now().plusDays(7) : LocalDate.parse(expiresOn);
        long id = insert("""
                INSERT INTO sales_quote (business_id,store_id,customer_id,quote_number,version_no,status,expires_on,
                  total_amount,deposit_amount,paid_amount,notes)
                VALUES (:business,:store,:customer,:number,1,'DRAFT',:expiry,:total,:deposit,0,:notes)
                """, new MapSqlParameterSource("business", businessId(storeId)).addValue("store", storeId)
                .addValue("customer", customerId).addValue("number", number).addValue("expiry", expiry)
                .addValue("total", total).addValue("deposit", deposit == null ? BigDecimal.ZERO : deposit)
                .addValue("notes", notes));
        for (var line : lines) {
            db.update("""
                    INSERT INTO sales_quote_line (quote_id,description,quantity,unit_price)
                    VALUES (:quote,:description,:quantity,:price)
                    """, Map.of("quote", id, "description", line.description(), "quantity", line.quantity(),
                    "price", line.unitPrice()));
        }
        return quote(id);
    }

    @Transactional
    public Quote versionQuote(Long storeId, Long id, String expiresOn, BigDecimal deposit, String notes, List<QuoteLine> lines) {
        staffStore(storeId);
        Quote current = requireQuote(storeId, id);
        if (Set.of("PAID", "EXPIRED", "SUPERSEDED").contains(current.status())) {
            throw new IllegalArgumentException("This quote cannot be versioned");
        }
        db.update("UPDATE sales_quote SET status='SUPERSEDED' WHERE id=:id", Map.of("id", id));
        Quote created = createQuote(storeId, current.customerId(), expiresOn, deposit, notes,
                lines == null || lines.isEmpty() ? current.lines() : lines);
        db.update("UPDATE sales_quote SET quote_number=:number, version_no=:version WHERE id=:id",
                Map.of("number", current.quoteNumber(), "version", current.versionNo() + 1, "id", created.id()));
        return quote(created.id());
    }

    @Transactional
    public Quote sendQuote(Long storeId, Long id) {
        staffStore(storeId);
        Quote quote = requireQuote(storeId, id);
        if (!"DRAFT".equals(quote.status())) throw new IllegalArgumentException("Only a draft quote can be sent");
        db.update("UPDATE sales_quote SET status='SENT' WHERE id=:id", Map.of("id", id));
        notifyCustomer(quote.customerId(), storeId, "QUOTE", id, "Quote ready",
                quote.quoteNumber() + " v" + quote.versionNo() + " expires " + quote.expiresOn());
        return quote(id);
    }

    @Transactional
    public Quote approveQuote(Long id) {
        Quote quote = ownQuote(id);
        if (!"SENT".equals(quote.status())) throw new IllegalArgumentException("This quote cannot be approved");
        db.update("UPDATE sales_quote SET status='APPROVED' WHERE id=:id", Map.of("id", id));
        return quote(id);
    }

    @Transactional
    public Quote payQuote(Long storeId, Long id, String kind, BigDecimal amount) {
        if (storeId != null) staffStore(storeId);
        Quote quote = storeId == null ? ownQuote(id) : requireQuote(storeId, id);
        if (!Set.of("APPROVED", "DEPOSIT_PAID", "SENT").contains(quote.status())) {
            throw new IllegalArgumentException("This quote cannot take a cash payment");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Enter a cash amount");
        }
        String paymentKind = "BALANCE".equalsIgnoreCase(kind) ? "BALANCE" : "DEPOSIT";
        db.update("""
                INSERT INTO sales_quote_payment (quote_id,kind,amount,payment_status)
                VALUES (:quote,:kind,:amount,'PAYMENT_COMPLETED')
                """, Map.of("quote", id, "kind", paymentKind, "amount", amount));
        BigDecimal paid = quote.paidAmount().add(amount);
        String status = paid.compareTo(quote.totalAmount()) >= 0 ? "PAID"
                : paid.compareTo(quote.depositAmount()) >= 0 ? "DEPOSIT_PAID" : quote.status();
        db.update("UPDATE sales_quote SET paid_amount=:paid, status=:status WHERE id=:id",
                Map.of("paid", paid, "status", status, "id", id));
        notifyCustomer(quote.customerId(), quote.storeId(), "QUOTE", id, "Quote payment recorded",
                paymentKind + " " + amount);
        return quote(id);
    }

    public List<JobCard> jobs(Long storeId) {
        staffStore(storeId);
        return db.query("SELECT id FROM job_card WHERE store_id=:store ORDER BY id DESC",
                Map.of("store", storeId), (r, i) -> job(r.getLong(1)));
    }

    public List<JobCard> customerJobs() {
        List<Long> customers = ownCustomerIds();
        if (customers.isEmpty()) return List.of();
        return db.query("SELECT id FROM job_card WHERE customer_id IN (:customers) ORDER BY id DESC",
                Map.of("customers", customers), (r, i) -> job(r.getLong(1)));
    }

    @Transactional
    public JobCard intake(Long storeId, Long customerId, Long bookingId, String title, String intakeNote) {
        staffStore(storeId);
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Job title is required");
        long id = insert("""
                INSERT INTO job_card (business_id,store_id,customer_id,booking_id,title,intake_note,status)
                VALUES (:business,:store,:customer,:booking,:title,:note,'INTAKE')
                """, new MapSqlParameterSource("business", businessId(storeId)).addValue("store", storeId)
                .addValue("customer", customerId).addValue("booking", bookingId)
                .addValue("title", title.trim()).addValue("note", intakeNote));
        jobEvent(id, "INTAKE", intakeNote);
        notifyCustomer(customerId, storeId, "JOB", id, "Job card opened", title.trim());
        return job(id);
    }

    @Transactional
    public JobCard estimate(Long storeId, Long id, BigDecimal amount) {
        staffStore(storeId);
        requireJob(storeId, id);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException("Enter an estimate");
        db.update("UPDATE job_card SET estimate_amount=:amount, status='ESTIMATED', customer_approved=0 WHERE id=:id",
                Map.of("amount", amount, "id", id));
        jobEvent(id, "ESTIMATED", amount.toPlainString());
        var job = job(id);
        notifyCustomer(job.customerId(), storeId, "JOB", id, "Job estimate ready", amount.toPlainString());
        return job;
    }

    @Transactional
    public JobCard approveJob(Long id) {
        JobCard job = ownJob(id);
        if (!"ESTIMATED".equals(job.status())) throw new IllegalArgumentException("This estimate cannot be approved");
        db.update("UPDATE job_card SET customer_approved=1, status='APPROVED' WHERE id=:id", Map.of("id", id));
        jobEvent(id, "APPROVED", "Customer approved");
        return job(id);
    }

    @Transactional
    public JobCard updateJob(Long storeId, Long id, String status, String handoverNote) {
        staffStore(storeId);
        JobCard job = requireJob(storeId, id);
        String next = status == null ? job.status() : status;
        if (!JOB_STATUSES.contains(next)) throw new IllegalArgumentException("Unknown job status");
        if ("HANDED_OVER".equals(next) && (handoverNote == null || handoverNote.isBlank()) && job.handoverNote() == null) {
            throw new IllegalArgumentException("Add a handover note");
        }
        db.update("UPDATE job_card SET status=:status, handover_note=COALESCE(:note, handover_note) WHERE id=:id",
                new MapSqlParameterSource("status", next).addValue("note", handoverNote).addValue("id", id));
        jobEvent(id, next, handoverNote);
        notifyCustomer(job.customerId(), storeId, "JOB", id, "Job update", next);
        return job(id);
    }

    public List<JobEvent> jobHistory(Long storeId, Long id) {
        staffStore(storeId);
        requireJob(storeId, id);
        return db.query("SELECT id,status,detail,created_at FROM job_card_event WHERE job_card_id=:id ORDER BY id",
                Map.of("id", id), (r, i) -> new JobEvent(r.getLong("id"), r.getString("status"),
                        r.getString("detail"), r.getTimestamp("created_at").toLocalDateTime().toString()));
    }

    public List<BranchRow> branchReport(Long businessId) {
        security.validateBusinessAccess(businessId);
        List<Long> stores = security.getAccessibleStoreIds();
        var params = new MapSqlParameterSource("business", businessId);
        String filter = "";
        if (stores != null) {
            if (stores.isEmpty()) return List.of();
            filter = " AND s.id IN (:stores)";
            params.addValue("stores", stores);
        }
        return db.query("""
                SELECT s.id, s.store_name,
                  (SELECT COUNT(*) FROM orders o WHERE o.store_id=s.id) orders,
                  (SELECT COALESCE(SUM(o.total_amount),0) FROM orders o WHERE o.store_id=s.id
                     AND o.status IN ('COMPLETED','DELIVERED','PICKUP_COMPLETED')) sales,
                  (SELECT COUNT(*) FROM booking_details b WHERE b.store_id=s.id) bookings,
                  (SELECT COUNT(*) FROM job_card j WHERE j.store_id=s.id AND j.status NOT IN ('HANDED_OVER','CANCELLED')) open_jobs,
                  (SELECT COUNT(*) FROM sales_quote q WHERE q.store_id=s.id AND q.status NOT IN ('PAID','EXPIRED','SUPERSEDED')) quotes
                FROM store s
                WHERE s.business_id=:business AND s.status=1
                """ + filter + " ORDER BY s.store_name", params, (r, i) -> new BranchRow(
                r.getLong("id"), r.getString("store_name"), r.getInt("orders"), r.getBigDecimal("sales"),
                r.getInt("bookings"), r.getInt("open_jobs"), r.getInt("quotes")));
    }

    Long linkedCustomer(Long storeId) {
        return db.query("SELECT id FROM customers WHERE user_id=:user AND store_id=:store LIMIT 1",
                Map.of("user", security.getCurrentUserId(), "store", storeId),
                rs -> rs.next() ? rs.getLong(1) : null);
    }

    public void requireCustomerStore(Long storeId) {
        if (linkedCustomer(storeId) != null) return;
        Integer seats = db.queryForObject("""
                SELECT COUNT(*) FROM customer_subscription_seat seat
                JOIN customer_subscription sold ON sold.id=seat.subscription_id
                WHERE sold.store_id=:store AND (seat.user_id=:user OR seat.customer_id IN (
                  SELECT id FROM customers WHERE user_id=:user))
                """, Map.of("store", storeId, "user", security.getCurrentUserId()), Integer.class);
        if (seats == null || seats == 0) throw new AccessDeniedException("Store unavailable");
    }

    @Scheduled(fixedDelay = 3600000)
    void expireQuotes() {
        db.getJdbcTemplate().update("""
                UPDATE sales_quote SET status='EXPIRED'
                WHERE status IN ('DRAFT','SENT','APPROVED','DEPOSIT_PAID') AND expires_on < CURRENT_DATE
                """);
        db.getJdbcTemplate().update("""
                UPDATE serialized_item SET status='AVAILABLE', reserved_until=NULL
                WHERE status='RESERVED' AND reserved_until IS NOT NULL AND reserved_until < NOW()
                """);
    }

    private void staffStore(Long storeId) {
        security.validateStoreAccess(storeId);
        security.requireOperationalStore(storeId);
    }

    private Long businessId(Long storeId) {
        Long id = db.query("SELECT business_id FROM store WHERE id=:id", Map.of("id", storeId),
                rs -> rs.next() ? rs.getLong(1) : null);
        if (id == null) throw new IllegalArgumentException("Store not found");
        return id;
    }

    private SerialItem requireSerial(Long storeId, Long id) {
        SerialItem item = serial(id);
        if (item.storeId() != storeId) throw new AccessDeniedException("Serial belongs to another store");
        return item;
    }

    private SerialItem requireVisibleSerial(Long storeId, Long id) {
        SerialItem item = serial(id);
        if (!businessId(storeId).equals(businessId(item.storeId()))) {
            throw new AccessDeniedException("Serial belongs to another business");
        }
        if (item.storeId() == storeId) return item;
        Integer seen = db.queryForObject("""
                SELECT COUNT(*) FROM serialized_item_event WHERE item_id=:id AND store_id=:store
                """, Map.of("id", id, "store", storeId), Integer.class);
        if (seen == null || seen == 0) throw new AccessDeniedException("Serial belongs to another store");
        return item;
    }

    private SerialItem serial(Long id) {
        SerialItem item = db.query("""
                SELECT id,store_id,store_product_id,serial_code,status,reserved_until
                FROM serialized_item WHERE id=:id
                """, Map.of("id", id), rs -> rs.next() ? serialRow(rs, 0) : null);
        if (item == null) throw new IllegalArgumentException("Serial not found");
        return item;
    }

    private SerialItem serialRow(java.sql.ResultSet r, int i) throws java.sql.SQLException {
        return new SerialItem(r.getLong("id"), r.getLong("store_id"), r.getLong("store_product_id"),
                r.getString("serial_code"), r.getString("status"),
                r.getTimestamp("reserved_until") == null ? null : r.getTimestamp("reserved_until").toLocalDateTime().toString());
    }

    private void event(long itemId, Long storeId, String name, String detail) {
        db.update("""
                INSERT INTO serialized_item_event (item_id,store_id,event_name,detail,created_by)
                VALUES (:item,:store,:name,:detail,:user)
                """, new MapSqlParameterSource("item", itemId).addValue("store", storeId)
                .addValue("name", name).addValue("detail", detail).addValue("user", currentUser()));
    }

    private Quote requireQuote(Long storeId, Long id) {
        Quote quote = quote(id);
        if (quote.storeId() != storeId) throw new AccessDeniedException("Quote belongs to another store");
        return quote;
    }

    private Quote ownQuote(Long id) {
        Quote quote = quote(id);
        if (quote.customerId() == null || !ownCustomerIds().contains(quote.customerId())) {
            throw new AccessDeniedException("This quote belongs to another customer");
        }
        return quote;
    }

    private Quote quote(Long id) {
        var header = db.query("""
                SELECT id,store_id,customer_id,quote_number,version_no,status,expires_on,total_amount,
                       deposit_amount,paid_amount,notes
                FROM sales_quote WHERE id=:id
                """, Map.of("id", id), rs -> {
            if (!rs.next()) return null;
            List<QuoteLine> lines = db.query("""
                    SELECT description,quantity,unit_price FROM sales_quote_line WHERE quote_id=:id ORDER BY id
                    """, Map.of("id", id), (r, i) -> new QuoteLine(r.getString("description"),
                    r.getInt("quantity"), r.getBigDecimal("unit_price")));
            BigDecimal total = rs.getBigDecimal("total_amount");
            BigDecimal paid = rs.getBigDecimal("paid_amount");
            return new Quote(rs.getLong("id"), rs.getLong("store_id"),
                    rs.getObject("customer_id") == null ? null : rs.getLong("customer_id"),
                    rs.getString("quote_number"), rs.getInt("version_no"), rs.getString("status"),
                    rs.getDate("expires_on").toLocalDate().toString(), total, rs.getBigDecimal("deposit_amount"),
                    paid, total.subtract(paid), rs.getString("notes"), lines);
        });
        if (header == null) throw new IllegalArgumentException("Quote not found");
        return header;
    }

    private int nextQuoteNumber(Long storeId) {
        Integer count = db.queryForObject("SELECT COUNT(DISTINCT quote_number) FROM sales_quote WHERE store_id=:store",
                Map.of("store", storeId), Integer.class);
        return (count == null ? 0 : count) + 1;
    }

    private JobCard requireJob(Long storeId, Long id) {
        JobCard job = job(id);
        if (job.storeId() != storeId) throw new AccessDeniedException("Job card belongs to another store");
        return job;
    }

    private JobCard ownJob(Long id) {
        JobCard job = job(id);
        if (job.customerId() == null || !ownCustomerIds().contains(job.customerId())) {
            throw new AccessDeniedException("This job card belongs to another customer");
        }
        return job;
    }

    private JobCard job(Long id) {
        JobCard job = db.query("""
                SELECT id,store_id,customer_id,booking_id,title,intake_note,estimate_amount,status,
                       customer_approved,handover_note
                FROM job_card WHERE id=:id
                """, Map.of("id", id), rs -> rs.next() ? new JobCard(rs.getLong("id"), rs.getLong("store_id"),
                rs.getObject("customer_id") == null ? null : rs.getLong("customer_id"),
                rs.getObject("booking_id") == null ? null : rs.getLong("booking_id"),
                rs.getString("title"), rs.getString("intake_note"), rs.getBigDecimal("estimate_amount"),
                rs.getString("status"), rs.getBoolean("customer_approved"), rs.getString("handover_note")) : null);
        if (job == null) throw new IllegalArgumentException("Job card not found");
        return job;
    }

    private void jobEvent(long id, String status, String detail) {
        db.update("INSERT INTO job_card_event (job_card_id,status,detail,created_by) VALUES (:id,:status,:detail,:user)",
                new MapSqlParameterSource("id", id).addValue("status", status)
                        .addValue("detail", detail).addValue("user", currentUser()));
    }

    private List<Long> ownCustomerIds() {
        return db.query("SELECT id FROM customers WHERE user_id=:user",
                Map.of("user", security.getCurrentUserId()), (r, i) -> r.getLong(1));
    }

    private void notifyCustomer(Long customerId, Long storeId, String kind, Long resourceId, String title, String detail) {
        if (customerId == null) return;
        Long userId = db.query("SELECT user_id FROM customers WHERE id=:id", Map.of("id", customerId),
                rs -> rs.next() && rs.getObject(1) != null ? rs.getLong(1) : null);
        notices.notifyUser(userId, storeId, kind, resourceId, title, detail);
    }

    private long insert(String sql, MapSqlParameterSource params) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        db.update(sql, params, keys, new String[] {"id"});
        Number key = keys.getKey();
        if (key == null) throw new IllegalStateException("Could not save the record");
        return key.longValue();
    }

    private Long currentUser() {
        try {
            return security.getCurrentUserId();
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
