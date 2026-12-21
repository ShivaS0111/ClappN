package biz.craftline.server.feature.ordermanagement.domain.model;

import biz.craftline.server.feature.customermanagement.domain.model.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.stream.Collectors;
import java.util.stream.Stream;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BillingCustomer {
    @Column(name = "billing_name", length = 512, updatable = false)
    private String name;
    @Column(name = "billing_phone", updatable = false)
    private String phone;
    @Column(name = "billing_address", length = 2048, updatable = false)
    private String address;
    @Column(name = "billing_guest", updatable = false)
    private Boolean guest;

    private static String join(String separator, String... values) {
        return Stream.of(values).filter(v -> v != null && !v.isBlank())
                .map(String::strip).collect(Collectors.joining(separator));
    }

    public static BillingCustomer capture(Customer customer) {
        String name = join(" ", customer.getFirstName(), customer.getLastName());
        return new BillingCustomer(name.isEmpty() ? "Customer #" + customer.getId() : name,
                customer.getPhone(), join(", ", customer.getAddress(), customer.getCity(),
                customer.getState(), customer.getZipCode(), customer.getCountry()), false);
    }

    public static BillingCustomer legacy(Long id) {
        return new BillingCustomer(id == null ? "Guest Customer" : "Customer #" + id,
                null, null, id == null);
    }

    public BillingCustomer visibleTo(boolean canRead) {
        return canRead || Boolean.TRUE.equals(guest) ? this
                : new BillingCustomer("Registered customer", null, null, false);
    }
}
