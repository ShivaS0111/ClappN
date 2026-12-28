package biz.craftline.server.feature.analytics;

import biz.craftline.server.feature.analytics.AnalyticsReport.*;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.paymentmanagement.application.PaymentStatuses;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;

/** Builds an analytics report from rows already limited to the caller's stores. */
final class AnalyticsCalculator {
    static final int LOW_STOCK = 5;
    private static final int TOP = 10;
    private static final int MAX_POINTS = 400;

    record Store(long id, String name, Long businessId, String country, String currency) {}
    record Order(long id, long storeId, Long customerId, LocalDate day, BigDecimal total, String status,
                 String currency, boolean pickup, boolean delivery, String method, String payment,
                 BigDecimal refunded) {}
    record Line(long orderId, long type, long itemId, String name, int quantity, BigDecimal revenue) {}
    record Customer(long id, Long storeId, Long businessId, Long userId, String name, String phone, String city,
                    String state, String zip, String country, LocalDate joined) {}
    record Offering(String type, long id, long storeId, String name, Integer stock) {}
    record Booking(long id, long storeId, LocalDate day, String status, String location, Long staffId,
                   String staff, BigDecimal revenue) {}
    record Subscription(long storeId, String status, LocalDate start, boolean renewal) {}
    record Input(List<Store> stores, List<Order> orders, List<Line> lines, List<Customer> customers,
                 List<Offering> offerings, List<Booking> bookings, List<Subscription> subscriptions) {}
    record Access(boolean customers, boolean bookings, boolean subscriptions) {}

    private final Input in;
    private final LocalDate from;
    private final LocalDate to;
    private final LocalDate prevFrom;
    private final LocalDate prevTo;
    private final String granularity;
    private final String currency;
    private final Map<Long, Store> stores = new LinkedHashMap<>();
    private final Map<Long, Customer> customers = new HashMap<>();
    private final List<Order> current;
    private final List<Order> previous;
    private final List<Order> sales;
    private final List<Order> previousSales;

    AnalyticsCalculator(Input in, LocalDate from, LocalDate to, String granularity, String currency) {
        this.in = in;
        this.from = from;
        this.to = to;
        this.currency = currency;
        if (from != null) {
            long days = ChronoUnit.DAYS.between(from, to) + 1;
            prevTo = from.minusDays(1);
            prevFrom = prevTo.minusDays(days - 1);
        } else {
            prevFrom = null;
            prevTo = null;
        }
        this.granularity = granularity(granularity, from, to);
        for (Store store : in.stores()) stores.put(store.id(), store);
        for (Customer customer : in.customers()) customers.put(customer.id(), customer);
        List<Order> scoped = in.orders().stream().filter(o -> currency.equals(o.currency())).toList();
        current = scoped.stream().filter(o -> within(o.day(), from, to)).toList();
        previous = prevFrom == null ? List.of() : scoped.stream().filter(o -> within(o.day(), prevFrom, prevTo)).toList();
        sales = current.stream().filter(AnalyticsCalculator::settled).toList();
        previousSales = previous.stream().filter(AnalyticsCalculator::settled).toList();
    }

    static LocalDate previousStart(LocalDate from, LocalDate to) {
        if (from == null) return null;
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return from.minusDays(days);
    }

    static String granularity(String requested, LocalDate from, LocalDate to) {
        String value = requested == null ? "" : requested.strip().toUpperCase(Locale.ROOT);
        if (Set.of("DAY", "WEEK", "MONTH", "YEAR").contains(value)) {
            if (from != null && "DAY".equals(value) && ChronoUnit.DAYS.between(from, to) >= MAX_POINTS) return "WEEK";
            return value;
        }
        if (from == null) return "MONTH";
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return days <= 45 ? "DAY" : days <= 180 ? "WEEK" : days <= 1100 ? "MONTH" : "YEAR";
    }

    AnalyticsReport build(List<String> currencies, Access access) {
        BigDecimal revenue = sum(sales);
        BigDecimal before = sum(previousSales);
        BigDecimal aov = average(revenue, sales.size());
        BigDecimal previousAov = average(before, previousSales.size());
        List<Order> refunds = current.stream().filter(o -> PaymentStatuses.isRefunded(o.payment())).toList();
        BigDecimal refunded = refunds.stream().map(o -> o.refunded() != null ? o.refunded() : o.total())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Customers people = customers(access);
        long products = in.offerings().stream().filter(o -> "PRODUCT".equals(o.type())).count();
        long services = in.offerings().stream().filter(o -> "SERVICE".equals(o.type())).count();
        Kpis kpis = new Kpis(revenue, growth(revenue, before), current.size(), growth(current.size(), previous.size()),
                sales.size(), aov, growth(aov, previousAov), people.total(), products, services, refunds.size(), money(refunded));
        return new AnalyticsReport(text(from), text(to), text(prevFrom), text(prevTo), granularity, currency, currencies,
                stores.values().stream().map(s -> new StoreRef(s.id(), s.name())).toList(), kpis,
                sales(revenue, before), orders(), catalog(), people, payments(refunds.size(), refunded), geography(),
                access.bookings() ? services(access) : null, branches());
    }

    private Sales sales(BigDecimal revenue, BigDecimal before) {
        Map<Long, Order> byId = index(sales);
        Map<String, Acc> types = new HashMap<>();
        Map<String, Set<Long>> typeOrders = new HashMap<>();
        for (Line line : in.lines()) {
            if (!byId.containsKey(line.orderId())) continue;
            String type = itemType(line.type());
            Acc acc = types.computeIfAbsent(type, k -> new Acc());
            acc.amount = acc.amount.add(line.revenue());
            if (typeOrders.computeIfAbsent(type, k -> new HashSet<>()).add(line.orderId())) acc.count++;
        }
        return new Sales(revenue, before, growth(revenue, before), trend(sales, previousSales),
                slices(sales, AnalyticsCalculator::method), slices(types), slices(sales, AnalyticsCalculator::channel));
    }

    private List<Point> trend(List<Order> now, List<Order> then) {
        List<LocalDate> buckets = buckets(now.stream().map(Order::day).toList());
        Map<LocalDate, Acc> current = new HashMap<>();
        for (Order o : now) current.computeIfAbsent(bucket(o.day()), k -> new Acc()).add(o.total());
        Map<Integer, BigDecimal> earlier = new HashMap<>();
        if (prevFrom != null) {
            LocalDate start = bucket(prevFrom);
            for (Order o : then) earlier.merge(offset(start, bucket(o.day())), o.total(), BigDecimal::add);
        }
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < buckets.size(); i++) {
            Acc acc = current.getOrDefault(buckets.get(i), new Acc());
            points.add(new Point(buckets.get(i).toString(), acc.count, money(acc.amount),
                    prevFrom == null ? null : money(earlier.getOrDefault(i, BigDecimal.ZERO))));
        }
        return points;
    }

    private Orders orders() {
        long pending = 0, completed = 0, cancelled = 0, returned = 0, other = 0;
        for (Order o : current) {
            String status = LifecycleStatuses.order(o.status(), o.pickup());
            if (settled(o)) completed++;
            else if ("RETURNED".equals(status) || "EXCHANGED".equals(status)) returned++;
            else if (Set.of("CANCELLED", "REJECTED", "EXPIRED", "FAILED").contains(status)) cancelled++;
            else if (LifecycleStatuses.isOpenOrder(o.status(), o.pickup())) pending++;
            else other++;
        }
        return new Orders(current.size(), pending, completed, cancelled, returned, other,
                slices(current, o -> LifecycleStatuses.order(o.status(), o.pickup())));
    }

    private Catalog catalog() {
        Map<Long, Order> now = index(sales);
        Map<Long, Order> then = index(previousSales);
        Map<String, ItemAcc> items = new LinkedHashMap<>();
        for (Offering o : in.offerings()) {
            if (!currency.equals(stores.get(o.storeId()).currency())) continue;
            items.put(key(o.type(), o.storeId(), o.id()), new ItemAcc(o.type(), o.id(), o.storeId(), o.name(), o.stock()));
        }
        for (Line line : in.lines()) {
            Order order = now.get(line.orderId());
            Order old = order == null ? then.get(line.orderId()) : null;
            Order source = order != null ? order : old;
            if (source == null) continue;
            String type = itemType(line.type());
            ItemAcc item = items.computeIfAbsent(key(type, source.storeId(), line.itemId()),
                    k -> new ItemAcc(type, line.itemId(), source.storeId(), line.name(), null));
            if (order != null) {
                item.quantity += line.quantity();
                item.orders.add(order.id());
                item.revenue = item.revenue.add(line.revenue());
            } else {
                item.previous = item.previous.add(line.revenue());
            }
        }
        List<Item> rows = items.values().stream().map(i -> new Item(i.type, i.id, i.storeId, storeName(i.storeId),
                        i.name == null || i.name.isBlank() ? "Item #" + i.id : i.name, i.quantity, i.orders.size(),
                        money(i.revenue), money(i.previous), growth(i.revenue, i.previous), i.stock))
                .sorted(Comparator.comparing(Item::revenue).reversed().thenComparing(Item::name)).toList();
        List<Item> best = rows.stream().filter(i -> i.quantity() > 0)
                .sorted(Comparator.comparingLong(Item::quantity).reversed().thenComparing(Item::revenue, Comparator.reverseOrder()))
                .limit(TOP).toList();
        List<Item> least = rows.stream().filter(i -> "PRODUCT".equals(i.type()) || "SERVICE".equals(i.type()))
                .sorted(Comparator.comparingLong(Item::quantity).thenComparing(Item::revenue).thenComparing(Item::name))
                .limit(TOP).toList();
        List<Stock> stock = in.offerings().stream().filter(o -> "PRODUCT".equals(o.type()))
                .map(o -> new Stock(o.id(), o.storeId(), storeName(o.storeId()), o.name(), o.stock() == null ? 0 : o.stock()))
                .sorted(Comparator.comparingInt(Stock::available).thenComparing(Stock::name)).toList();
        return new Catalog(rows, best, least,
                stock.stream().filter(s -> s.available() > 0 && s.available() < LOW_STOCK).toList(),
                stock.stream().filter(s -> s.available() <= 0).toList(), LOW_STOCK);
    }

    private Customers customers(Access access) {
        Map<String, List<Customer>> people = new LinkedHashMap<>();
        for (Customer c : in.customers()) people.computeIfAbsent(person(c), k -> new ArrayList<>()).add(c);
        List<LocalDate> joined = new ArrayList<>();
        for (List<Customer> group : people.values()) {
            group.stream().map(Customer::joined).filter(Objects::nonNull).min(Comparator.naturalOrder())
                    .filter(day -> within(day, from, to)).ifPresent(joined::add);
        }
        Map<String, List<Order>> history = new HashMap<>();
        for (Order o : in.orders()) {
            Customer c = o.customerId() == null ? null : customers.get(o.customerId());
            if (c != null && settled(o) && !o.day().isAfter(to)) history.computeIfAbsent(person(c), k -> new ArrayList<>()).add(o);
        }
        long active = 0, returning = 0, earlier = 0, retained = 0;
        for (List<Order> orders : history.values()) {
            boolean now = orders.stream().anyMatch(o -> within(o.day(), from, to));
            if (now) {
                active++;
                if (orders.size() > 1) returning++;
            }
            if (prevFrom != null && orders.stream().anyMatch(o -> within(o.day(), prevFrom, prevTo))) {
                earlier++;
                if (now) retained++;
            }
        }
        Double retention = prevFrom == null || earlier == 0 ? null : round(retained * 100.0 / earlier);
        long guests = sales.stream().filter(o -> o.customerId() == null || !customers.containsKey(o.customerId())).count();
        Map<LocalDate, Long> acquired = new HashMap<>();
        for (LocalDate day : joined) acquired.merge(bucket(day), 1L, Long::sum);
        List<Point> acquisition = buckets(joined).stream()
                .map(b -> new Point(b.toString(), acquired.getOrDefault(b, 0L), BigDecimal.ZERO, null)).toList();
        List<TopCustomer> top = new ArrayList<>();
        if (access.customers()) {
            Map<String, List<Order>> spend = new HashMap<>();
            for (Order o : sales) {
                Customer c = o.customerId() == null ? null : customers.get(o.customerId());
                if (c != null) spend.computeIfAbsent(person(c), k -> new ArrayList<>()).add(o);
            }
            for (List<Order> orders : spend.values()) {
                Order latest = orders.stream().max(Comparator.comparing(Order::day).thenComparingLong(Order::id)).orElseThrow();
                Customer c = customers.get(latest.customerId());
                top.add(new TopCustomer(c.id(), c.name(), storeName(latest.storeId()), orders.size(), sum(orders)));
            }
            top.sort(Comparator.comparing(TopCustomer::spent).reversed().thenComparing(TopCustomer::name));
        }
        return new Customers(people.size(), joined.size(), active, returning, retention, guests, acquisition,
                top.stream().limit(TOP).toList());
    }

    private Payments payments(long refunded, BigDecimal refundedAmount) {
        List<Order> paid = new ArrayList<>(), failed = new ArrayList<>(), pending = new ArrayList<>();
        for (Order o : current) {
            if (o.method() == null && o.payment() == null) continue;
            if (PaymentStatuses.isCompleted(o.payment())) paid.add(o);
            else if (PaymentStatuses.isFailed(o.payment())) failed.add(o);
            else if (PaymentStatuses.isPending(o.payment()) && LifecycleStatuses.isOpenOrder(o.status(), o.pickup())) pending.add(o);
        }
        return new Payments(slices(paid, AnalyticsCalculator::method), paid.size(), sum(paid), failed.size(), sum(failed),
                pending.size(), sum(pending), refunded, money(refundedAmount));
    }

    private Geography geography() {
        long missing = in.customers().stream().filter(c -> blank(c.city()) && blank(c.state()) && blank(c.zip())).count();
        return new Geography(
                places(c -> country(c.country()), o -> {
                    Customer c = customer(o);
                    return country(c != null && !blank(c.country()) ? c.country() : stores.get(o.storeId()).country());
                }),
                places(Customer::state, o -> customer(o) == null ? null : customer(o).state()),
                places(Customer::city, o -> customer(o) == null ? null : customer(o).city()),
                places(Customer::zip, o -> customer(o) == null ? null : customer(o).zip()),
                missing);
    }

    private List<Place> places(Function<Customer, String> ofCustomer, Function<Order, String> ofOrder) {
        Map<String, String> names = new HashMap<>();
        Map<String, Set<String>> people = new HashMap<>();
        Map<String, Acc> revenue = new HashMap<>();
        for (Customer c : in.customers()) {
            String name = clean(ofCustomer.apply(c));
            if (name == null) continue;
            String key = name.toLowerCase(Locale.ROOT);
            names.putIfAbsent(key, name);
            people.computeIfAbsent(key, k -> new HashSet<>()).add(person(c));
        }
        for (Order o : sales) {
            String name = clean(ofOrder.apply(o));
            if (name == null) continue;
            String key = name.toLowerCase(Locale.ROOT);
            names.putIfAbsent(key, name);
            revenue.computeIfAbsent(key, k -> new Acc()).add(o.total());
        }
        return names.entrySet().stream().map(e -> {
            Acc acc = revenue.getOrDefault(e.getKey(), new Acc());
            return new Place(e.getValue(), people.getOrDefault(e.getKey(), Set.of()).size(), acc.count, money(acc.amount));
        }).sorted(Comparator.comparing(Place::revenue).reversed()
                .thenComparing(Comparator.comparingLong(Place::customers).reversed()).thenComparing(Place::name)).limit(50).toList();
    }

    private Services services(Access access) {
        List<Booking> rows = in.bookings().stream().filter(b -> b.day() != null && within(b.day(), from, to)).toList();
        long open = 0, completed = 0, cancelled = 0, noShows = 0;
        Map<String, Acc> statuses = new HashMap<>(), locations = new HashMap<>();
        Map<Long, List<Booking>> staff = new LinkedHashMap<>();
        for (Booking b : rows) {
            String status = LifecycleStatuses.booking(b.status());
            BigDecimal revenue = b.revenue() == null ? BigDecimal.ZERO : b.revenue();
            statuses.computeIfAbsent(status, k -> new Acc()).add(revenue);
            locations.computeIfAbsent(blank(b.location()) ? "STORE" : b.location().toUpperCase(Locale.ROOT), k -> new Acc()).add(revenue);
            if (LifecycleStatuses.closesBookingWork(status)) completed++;
            else if ("CUSTOMER_NO_SHOW".equals(status)) noShows++;
            else if (status.contains("CANCEL") || "REJECTED".equals(status)) cancelled++;
            else if (LifecycleStatuses.isOpenBooking(status)) open++;
            staff.computeIfAbsent(b.staffId() == null ? 0L : b.staffId(), k -> new ArrayList<>()).add(b);
        }
        List<Staff> team = staff.entrySet().stream().map(e -> {
            Booking first = e.getValue().get(0);
            String name = e.getKey() == 0L ? "Unassigned" : blank(first.staff()) ? "Employee " + e.getKey() : first.staff();
            return new Staff(e.getKey() == 0L ? null : e.getKey(), name, e.getValue().size(),
                    e.getValue().stream().filter(b -> LifecycleStatuses.closesBookingWork(b.status())).count(),
                    money(e.getValue().stream().map(b -> b.revenue() == null ? BigDecimal.ZERO : b.revenue()).reduce(BigDecimal.ZERO, BigDecimal::add)));
        }).sorted(Comparator.comparing(Staff::revenue).reversed().thenComparing(Comparator.comparingLong(Staff::bookings).reversed())).toList();
        Long active = null, fresh = null, renewals = null;
        if (access.subscriptions()) {
            active = in.subscriptions().stream().filter(s -> "ACTIVE".equalsIgnoreCase(s.status())).count();
            fresh = in.subscriptions().stream().filter(s -> !s.renewal() && within(s.start(), from, to)).count();
            renewals = in.subscriptions().stream().filter(s -> s.renewal() && within(s.start(), from, to)).count();
        }
        return new Services(rows.size(), open, completed, cancelled, noShows, slices(statuses), slices(locations), team,
                active, fresh, renewals);
    }

    private List<Branch> branches() {
        List<Branch> rows = new ArrayList<>();
        for (Store store : stores.values()) {
            List<Order> all = current.stream().filter(o -> o.storeId() == store.id()).toList();
            List<Order> sold = all.stream().filter(AnalyticsCalculator::settled).toList();
            BigDecimal revenue = sum(sold);
            BigDecimal before = sum(previousSales.stream().filter(o -> o.storeId() == store.id()).toList());
            long bookings = in.bookings().stream().filter(b -> b.storeId() == store.id() && b.day() != null && within(b.day(), from, to)).count();
            long people = in.customers().stream().filter(c -> Objects.equals(c.storeId(), store.id())).count();
            rows.add(new Branch(store.id(), store.name(), all.size(), sold.size(), revenue, average(revenue, sold.size()),
                    growth(revenue, before), bookings, people));
        }
        rows.sort(Comparator.comparing(Branch::revenue).reversed().thenComparing(Branch::store));
        return rows;
    }

    private List<LocalDate> buckets(List<LocalDate> days) {
        LocalDate start = from != null ? from : days.stream().min(Comparator.naturalOrder()).orElse(to);
        List<LocalDate> result = new ArrayList<>();
        LocalDate end = bucket(to);
        for (LocalDate b = bucket(start); !b.isAfter(end); b = next(b)) result.add(b);
        return result.size() > MAX_POINTS ? result.subList(result.size() - MAX_POINTS, result.size()) : result;
    }

    private LocalDate bucket(LocalDate day) {
        return switch (granularity) {
            case "WEEK" -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTH" -> day.withDayOfMonth(1);
            case "YEAR" -> day.withDayOfYear(1);
            default -> day;
        };
    }

    private LocalDate next(LocalDate day) {
        return switch (granularity) {
            case "WEEK" -> day.plusWeeks(1);
            case "MONTH" -> day.plusMonths(1);
            case "YEAR" -> day.plusYears(1);
            default -> day.plusDays(1);
        };
    }

    private int offset(LocalDate start, LocalDate day) {
        return (int) switch (granularity) {
            case "WEEK" -> ChronoUnit.WEEKS.between(start, day);
            case "MONTH" -> ChronoUnit.MONTHS.between(start, day);
            case "YEAR" -> ChronoUnit.YEARS.between(start, day);
            default -> ChronoUnit.DAYS.between(start, day);
        };
    }

    private Customer customer(Order o) {
        return o.customerId() == null ? null : customers.get(o.customerId());
    }

    private String storeName(long id) {
        Store store = stores.get(id);
        return store == null ? "Store" : store.name();
    }

    private Double growth(BigDecimal now, BigDecimal before) {
        if (prevFrom == null || before.signum() == 0) return null;
        return round(now.subtract(before).doubleValue() * 100 / before.doubleValue());
    }

    private Double growth(long now, long before) {
        return growth(BigDecimal.valueOf(now), BigDecimal.valueOf(before));
    }

    static String person(Customer c) {
        if (c.userId() != null) return "u" + c.userId();
        String phone = c.phone() == null ? "" : c.phone().replaceAll("\\D", "");
        return phone.length() >= 7 ? "p" + phone : "c" + c.id();
    }

    static boolean settled(Order o) {
        return LifecycleStatuses.isSettledSale(o.status(), o.pickup());
    }

    static String method(Order o) {
        String method = blank(o.method()) ? "UNSPECIFIED" : o.method().strip().toUpperCase(Locale.ROOT);
        return "CASH".equals(method) && o.delivery() ? "CASH_ON_DELIVERY" : method;
    }

    static String channel(Order o) {
        return o.delivery() ? "DELIVERY" : o.pickup() ? "CUSTOMER_PICKUP" : "IN_STORE";
    }

    static String itemType(long type) {
        return switch ((int) type) {
            case 1 -> "PRODUCT";
            case 2 -> "VIRTUAL";
            case 3 -> "SERVICE";
            case 4 -> "PACKAGE";
            case 5 -> "SUBSCRIPTION";
            default -> "OTHER";
        };
    }

    private static List<Slice> slices(List<Order> orders, Function<Order, String> by) {
        Map<String, Acc> groups = new HashMap<>();
        for (Order o : orders) groups.computeIfAbsent(by.apply(o), k -> new Acc()).add(o.total());
        return slices(groups);
    }

    private static List<Slice> slices(Map<String, Acc> groups) {
        return groups.entrySet().stream().map(e -> new Slice(e.getKey(), e.getValue().count, money(e.getValue().amount)))
                .sorted(Comparator.comparing(Slice::amount).reversed().thenComparing(Comparator.comparingLong(Slice::count).reversed())
                        .thenComparing(Slice::key)).toList();
    }

    private static Map<Long, Order> index(List<Order> orders) {
        Map<Long, Order> map = new HashMap<>();
        for (Order o : orders) map.put(o.id(), o);
        return map;
    }

    private static BigDecimal sum(List<Order> orders) {
        return money(orders.stream().map(Order::total).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal average(BigDecimal total, long count) {
        return count == 0 ? money(BigDecimal.ZERO) : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static boolean within(LocalDate day, LocalDate from, LocalDate to) {
        return day != null && (from == null || !day.isBefore(from)) && !day.isAfter(to);
    }

    private static String key(String type, long store, long id) {
        return type + ':' + store + ':' + id;
    }

    private static String text(LocalDate day) {
        return day == null ? null : day.toString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String country(String value) {
        String name = clean(value);
        if (name == null || name.length() != 2) return name;
        String code = name.toUpperCase(Locale.ROOT);
        return Arrays.asList(Locale.getISOCountries()).contains(code)
                ? new Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH) : name;
    }

    private static String clean(String value) {
        return blank(value) ? null : value.strip().replaceAll("\\s+", " ");
    }

    private static final class Acc {
        long count;
        BigDecimal amount = BigDecimal.ZERO;

        void add(BigDecimal value) {
            count++;
            amount = amount.add(value);
        }
    }

    private static final class ItemAcc {
        final String type;
        final long id;
        final long storeId;
        final String name;
        final Integer stock;
        long quantity;
        final Set<Long> orders = new HashSet<>();
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal previous = BigDecimal.ZERO;

        ItemAcc(String type, long id, long storeId, String name, Integer stock) {
            this.type = type;
            this.id = id;
            this.storeId = storeId;
            this.name = name;
            this.stock = stock;
        }
    }
}
