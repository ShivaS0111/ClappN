package biz.craftline.server.feature.invoicemanagement.application.service;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceItemEntity;
import biz.craftline.server.feature.invoicemanagement.infra.mapper.InvoiceEntityMapper;
import biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceItemRepository;
import biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceRepository;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceImplUnitTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceItemRepository invoiceItemRepository;
    @Mock private InvoiceEntityMapper mapper;
    @Mock private SecurityContextService securityContextService;
    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private InvoicePdfService invoicePdfService;
    @Mock private StoreRepository storeRepository;
    @Mock private BusinessActionAuthorization businessAuthorization;

    @InjectMocks
    private InvoiceServiceImpl invoiceService;

    @BeforeEach
    void setUp() {
        lenient().doNothing().when(securityContextService).validateStoreAccess(anyLong());
    }

    @Test
    void generate_requiresOrderId() {
        assertThrows(IllegalArgumentException.class, () -> invoiceService.generate(null, 1L));
    }

    @Test
    void generate_requiresStoreId() {
        assertThrows(IllegalArgumentException.class, () -> invoiceService.generate(1L, null));
    }

    @Test
    void generate_success() {
        orderForInvoice("COMPLETED", "PAID", 10.0);

        InvoiceEntity saved = InvoiceEntity.builder().id(5L).orderId(10L).storeId(1L)
                .totalAmount(BigDecimal.TEN).status(InvoiceStatus.GENERATED).build();
        when(invoiceRepository.save(any())).thenReturn(saved);

        OrderItemEntity oi = new OrderItemEntity();
        oi.setItemId(100L);
        oi.setQuantity(2);
        oi.setPrice(5.0);
        when(orderItemRepository.findByOrder_Id(10L)).thenReturn(List.of(oi));
        when(invoiceItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceItemRepository.findByInvoiceId(5L)).thenReturn(List.of());

        Invoice domain = Invoice.builder().id(5L).orderId(10L).storeId(1L).build();
        when(mapper.toDomain(eq(saved), anyList())).thenReturn(domain);

        Invoice result = invoiceService.generate(10L, 1L);
        assertEquals(5L, result.getId());
        verify(businessAuthorization).require(3L, "invoice.create");
        verify(invoiceItemRepository).save(any(InvoiceItemEntity.class));
    }

    @Test
    void generateForBookingAcceptsBookingUpdateAndKeepsPosGenerateOnInvoiceCreate() {
        orderForInvoice("COMPLETED", "PAID", 10.0);

        InvoiceEntity saved = InvoiceEntity.builder().id(5L).orderId(10L).storeId(1L)
                .totalAmount(BigDecimal.TEN).status(InvoiceStatus.GENERATED).build();
        when(invoiceRepository.save(any())).thenReturn(saved);

        OrderItemEntity oi = new OrderItemEntity();
        oi.setItemId(100L);
        oi.setQuantity(2);
        oi.setPrice(5.0);
        when(orderItemRepository.findByOrder_Id(10L)).thenReturn(List.of(oi));
        when(invoiceItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceItemRepository.findByInvoiceId(5L)).thenReturn(List.of());

        Invoice domain = Invoice.builder().id(5L).orderId(10L).storeId(1L).build();
        when(mapper.toDomain(eq(saved), anyList())).thenReturn(domain);

        Invoice result = invoiceService.generateForBooking(10L, 1L);
        assertEquals(5L, result.getId());
        verify(businessAuthorization).requireAny(3L, "booking.update", "invoice.create");
        verify(businessAuthorization, never()).require(3L, "invoice.create");
    }

    @Test
    void generateRejectsPaymentBeforeCompletion() {
        orderForInvoice("BLOCKED", "PAID", 10.0);

        assertThrows(IllegalStateException.class, () -> invoiceService.generate(10L, 1L));
        verify(invoiceRepository, never()).save(any());
        verifyNoInteractions(invoiceItemRepository);
    }

    @Test
    void generateRejectsIncompletePaymentAfterCompletion() {
        OrderEntity order = orderForInvoice("COMPLETED", "PENDING", null);
        assertThrows(IllegalStateException.class, () -> invoiceService.generate(10L, 1L));

        order.getPaymentInfo().setStatus("PAID");
        order.getPaymentInfo().setAmount(9.99);
        assertThrows(IllegalStateException.class, () -> invoiceService.generate(10L, 1L));
        verify(invoiceRepository, never()).save(any());
        verifyNoInteractions(invoiceItemRepository);
    }

    @Test
    void generateReusesActiveInvoiceWhenOrderHasOlderVoidedInvoices() {
        orderForInvoice("COMPLETED", "PAID", 10.0);
        InvoiceEntity active = InvoiceEntity.builder().id(5L).storeId(1L).status(InvoiceStatus.GENERATED).build();
        InvoiceEntity voided = InvoiceEntity.builder().id(4L).storeId(1L).status(InvoiceStatus.VOID).build();
        when(invoiceRepository.findByOrderIdOrderByIdDesc(10L)).thenReturn(List.of(active, voided));
        Invoice domain = Invoice.builder().id(5L).build();
        when(mapper.toDomain(eq(active), anyList())).thenReturn(domain);

        assertSame(domain, invoiceService.generate(10L, 1L));
        verify(invoiceRepository, never()).save(any());
    }

    private OrderEntity orderForInvoice(String status, String paymentStatus, Double paid) {
        PaymentInfoEntity payment = new PaymentInfoEntity();
        payment.setPaymentMethod("CASH");
        payment.setStatus(paymentStatus);
        payment.setAmount(paid);
        OrderEntity order = new OrderEntity();
        order.setId(10L);
        order.setStoreId(1L);
        order.setTotalAmount(BigDecimal.TEN);
        order.setStatus(status);
        order.setPaymentInfo(payment);
        when(orderRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(order));
        when(storeRepository.findById(1L)).thenReturn(Optional.of(StoreEntity.builder()
                .business(BusinessEntity.builder().id(3L).build()).build()));
        return order;
    }

    @Test
    void findByOrderId_present() {
        InvoiceEntity e = InvoiceEntity.builder().id(1L).orderId(10L).storeId(2L).build();
        when(invoiceRepository.findByOrderIdOrderByIdDesc(10L)).thenReturn(List.of(e));
        when(invoiceItemRepository.findByInvoiceId(1L)).thenReturn(List.of());
        Invoice domain = Invoice.builder().id(1L).build();
        when(mapper.toDomain(eq(e), anyList())).thenReturn(domain);

        assertTrue(invoiceService.findByOrderId(10L).isPresent());
        verify(securityContextService).validateStoreAccess(2L);
    }

    @Test
    void getById_notFound() {
        when(invoiceRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> invoiceService.getById(1L));
    }

    @Test
    void generate_orderNotFound() {
        when(orderRepository.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> invoiceService.generate(10L, 1L));
    }

    @Test
    void findByOrderId_empty() {
        when(invoiceRepository.findByOrderIdOrderByIdDesc(10L)).thenReturn(List.of());
        assertTrue(invoiceService.findByOrderId(10L).isEmpty());
    }

    @Test
    void getById_success() {
        InvoiceEntity e = InvoiceEntity.builder().id(1L).storeId(2L).build();
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(e));
        when(invoiceItemRepository.findByInvoiceId(1L)).thenReturn(List.of());
        Invoice domain = Invoice.builder().id(1L).build();
        when(mapper.toDomain(eq(e), anyList())).thenReturn(domain);

        assertEquals(1L, invoiceService.getById(1L).getId());
    }

    @Test
    void generatePdfBytes_delegates() {
        InvoiceEntity e = InvoiceEntity.builder().id(1L).storeId(2L).build();
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(e));
        when(invoiceItemRepository.findByInvoiceId(1L)).thenReturn(List.of());
        Invoice domain = Invoice.builder().id(1L).build();
        when(mapper.toDomain(eq(e), anyList())).thenReturn(domain);
        when(invoicePdfService.generatePdf(domain)).thenReturn(new byte[]{1, 2, 3});

        byte[] pdf = invoiceService.generatePdfBytes(1L);
        assertArrayEquals(new byte[]{1, 2, 3}, pdf);
    }
}
