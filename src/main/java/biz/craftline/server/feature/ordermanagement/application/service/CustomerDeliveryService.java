package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.customerapp.application.service.CustomerCatalog;
import biz.craftline.server.feature.customermanagement.infra.mapper.CustomerEntityMapper;
import biz.craftline.server.feature.inventorymanagement.application.enums.InventoryAction;
import biz.craftline.server.feature.inventorymanagement.application.enums.TransactionType;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotTransactionEntity;
import biz.craftline.server.feature.inventorymanagement.infra.entity.StoreInventoryTransactionEntity;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.StoreInventoryRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;
import biz.craftline.server.feature.ordermanagement.domain.model.DeliveryInfo;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.paymentmanagement.domain.model.PaymentInfo;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerDeliveryService {
    private final CapabilityEngine capabilities;
    private final CustomerCatalog catalog;
    private final StoreRepository stores;
    private final CustomerEntityMapper mapper;
    private final OrderServiceImpl checkout;
    private final ProductLotRepository lots;
    private final StoreInventoryRepository inventory;
    private final SecurityContextService auth;
    private final EntityManager em;

    public record Request(Long storeId, Long productId, int quantity, BigDecimal unitPrice, String currency, String address,
                          String prescriptionId, String prescriptionFileUrl) {
        public Request(Long storeId, Long productId, int quantity, BigDecimal unitPrice, String currency, String address) {
            this(storeId, productId, quantity, unitPrice, currency, address, null, null);
        }
    }
    public record Confirmation(Long id, Double total, String currency) {}
    public record Cart(Long storeId, String currency, List<CustomerPickupService.Item> items, String address,
                       String couponCode, String prescriptionId, String prescriptionFileUrl) {
        public Cart(Long storeId, String currency, List<CustomerPickupService.Item> items, String address, String couponCode) {
            this(storeId, currency, items, address, couponCode, null, null);
        }
    }

    @Transactional
    public Confirmation place(Request input) {
        return placeCart(new Cart(input.storeId(), input.currency(),
                List.of(new CustomerPickupService.Item(input.productId(), input.quantity(), input.unitPrice())),
                input.address(), null, input.prescriptionId(), input.prescriptionFileUrl()));
    }

    @Transactional
    public Confirmation placeCart(Cart cart) {
        if (cart.storeId() == null || cart.items() == null || cart.items().isEmpty() || cart.items().size() > 100)
            throw new IllegalArgumentException("Choose 1 to 100 products from one store");
        String address = cart.address() == null ? "" : cart.address().strip();
        if (address.isEmpty() || address.length() > 255)
            throw new IllegalArgumentException("Home delivery needs an address");
        var expected = new java.util.TreeMap<Long, BigDecimal>();
        for (var item : cart.items()) {
            if (item == null || item.productId() == null || item.quantity() < 1 || item.quantity() > 99
                    || item.unitPrice() == null || expected.put(item.productId(), item.unitPrice()) != null)
                throw new IllegalArgumentException("Choose distinct products with quantities from 1 to 99");
        }
        if (!Integer.valueOf(1).equals(stores.lockSalesStatus(cart.storeId())))
            throw new IllegalArgumentException("Store unavailable");
        var link = catalog.requireDeliveryCustomer(cart.storeId(), address);
        capabilities.require(cart.storeId(), Capability.DELIVERY);
        var lines = new java.util.ArrayList<OrderItem>();
        for (var item : cart.items()) {
            var offer = catalog.requireOffer(link.store(), "PRODUCT", item.productId());
            if (!offer.available() || !offer.currency().equals(cart.currency()) || !offer.delivery())
                throw new IllegalArgumentException("Product unavailable or currency changed. Refresh the catalog.");
            lines.add(OrderItem.builder().itemType(1L).itemIId(item.productId()).itemName(offer.name())
                    .quantity(item.quantity()).build());
        }
        PaymentInfo payment = new PaymentInfo();
        payment.setPaymentMethod("CASH");
        DeliveryInfo delivery = new DeliveryInfo();
        delivery.setDeliveryType("HOME_DELIVERY");
        delivery.setAddress(address);
        var request = Order.builder().storeId(cart.storeId()).customerId(link.customer().getId())
                .notes("Customer delivery").paymentInfo(payment).deliveryInfo(delivery).items(lines)
                .couponCode(cart.couponCode() == null || cart.couponCode().isBlank() ? null : cart.couponCode().strip())
                .prescriptionId(cart.prescriptionId()).prescriptionFileUrl(cart.prescriptionFileUrl())
                .build();
        var billing = BillingCustomer.capture(mapper.toDomain(link.customer()));
        var order = checkout.checkout(request, billing, this::reserve, true);
        for (var line : lines) {
            if (BigDecimal.valueOf(line.getPrice()).compareTo(expected.get(line.getItemIId())) != 0)
                throw new IllegalArgumentException("Price changed. Refresh the catalog before ordering.");
        }
        return new Confirmation(order.getId(), order.getTotalAmount(), order.getCurrencyCode());
    }

    private void reserve(Long store, Long product, int count, Long line) {
        if (!lots.existsByProductId(product)) {
            return;
        }
        var available = lots.findAvailableLotsInFefoOrderForUpdate(store, product, Pageable.unpaged());
        var stock = inventory.findByStoreIdAndProductId(store, product)
                .orElseThrow(() -> new IllegalArgumentException("Out of stock"));
        if (stock.getAvailable() < count) throw new IllegalArgumentException("Not enough stock for this quantity");
        int remaining = count;
        for (var lot : available) {
            int before = lot.getAvailable();
            int take = Math.min(before, remaining);
            if (take <= 0) continue;
            lot.setBlocked(lot.getBlocked() + take);
            em.persist(ProductLotTransactionEntity.builder().productLot(lot).type(TransactionType.BLOCK)
                    .quantityChange(take).beforeQuantity(before).afterQuantity(lot.getAvailable())
                    .unitPrice(BigDecimal.valueOf(lot.getUnitPrice())).reason("Customer delivery")
                    .referenceId(line.toString()).performedBy(auth.getCurrentUserId())
                    .correlationId(UUID.randomUUID().toString()).createdAt(LocalDateTime.now()).build());
            em.persist(OrderAllocatedLotEntity.builder().orderItemId(line).productLotId(lot.getId())
                    .allocatedQuantity(take).build());
            remaining -= take;
            if (remaining == 0) break;
        }
        if (remaining != 0) throw new IllegalArgumentException("Not enough stock for this quantity");
        stock.setAvailable(stock.getAvailable() - count);
        stock.setBlocked(stock.getBlocked() + count);
        em.persist(StoreInventoryTransactionEntity.builder().inventory(stock).action(InventoryAction.ADJUST)
                .quantityChange(count).reason("BLOCK").build());
    }
}
