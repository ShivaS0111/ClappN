package biz.craftline.server.feature.invoicemanagement.application.service;

import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.model.InvoiceItem;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InvoicePdfServiceTest {

    private final InvoicePdfService pdfService = new InvoicePdfService();

    @Test
    void generatePdf_returnsBytes() {
        Invoice invoice = Invoice.builder()
                .id(1L)
                .orderId(10L)
                .storeId(2L)
                .invoiceDate(LocalDateTime.of(2024, 1, 1, 12, 0))
                .status(InvoiceStatus.GENERATED)
                .totalAmount(BigDecimal.valueOf(25.50))
                .items(List.of(InvoiceItem.builder().productId(9L).quantity(2).unitPrice(BigDecimal.TEN).build()))
                .build();

        byte[] pdf = pdfService.generatePdf(invoice);
        assertNotNull(pdf);
        assertTrue(pdf.length > 100);
        assertEquals('%', (char) pdf[0]);
        assertEquals('P', (char) pdf[1]);
    }

    @Test
    void generatePdf_handlesNullItems() {
        Invoice invoice = Invoice.builder().id(2L).orderId(1L).storeId(1L)
                .status(InvoiceStatus.GENERATED).build();
        byte[] pdf = pdfService.generatePdf(invoice);
        assertTrue(pdf.length > 50);
    }

    @Test
    void generatePdf_identifiesProductAndServiceWithSameOfferingId() throws Exception {
        Invoice invoice = Invoice.builder()
                .id(1L).orderId(10L).storeId(2L)
                .subtotal(new BigDecimal("1748.00"))
                .discountAmount(new BigDecimal("140.00"))
                .gstAmount(new BigDecimal("246.53"))
                .gstExtra(new BigDecimal("183.44"))
                .totalAmount(new BigDecimal("1791.44"))
                .items(List.of(
                        InvoiceItem.builder().productId(1L).itemType(1L).itemName("Test product")
                                .quantity(2).unitPrice(new BigDecimal("575.00"))
                                .gstMode("EXTRA").gstRate(new BigDecimal("18.00"))
                                .cgstRate(new BigDecimal("9.00")).sgstRate(new BigDecimal("9.00"))
                                .gstAmount(new BigDecimal("183.44"))
                                .discountAmount(new BigDecimal("115.00")).build(),
                        InvoiceItem.builder().productId(1L).itemType(3L).itemName("Test service")
                                .quantity(2).unitPrice(new BigDecimal("299.00"))
                                .gstMode("INCLUDED").gstRate(new BigDecimal("12.00"))
                                .gstAmount(new BigDecimal("63.09"))
                                .discountAmount(BigDecimal.ZERO).build()))
                .build();

        PdfReader reader = new PdfReader(pdfService.generatePdf(invoice));
        try {
            String text = new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("\\s+", " ");
            assertTrue(text.contains("Product #1 Test product"), text);
            assertTrue(text.contains("Service #1 Test service"), text);
            assertTrue(text.contains("Discounts: 140.00"), text);
            assertTrue(text.contains("GST included: 63.09"), text);
            assertTrue(text.contains("GST extra: 183.44"), text);
            assertTrue(text.contains("Total: 1791.44"), text);
        } finally {
            reader.close();
        }
    }

    @Test
    void generatePdf_listsPackageProductsServicesAndQuantities() throws Exception {
        Invoice invoice = Invoice.builder()
                .id(3L).orderId(11L).storeId(1L)
                .status(InvoiceStatus.GENERATED)
                .totalAmount(new BigDecimal("210.00"))
                .items(List.of(InvoiceItem.builder()
                        .productId(1L).itemType(4L).itemName("Hair Care Combo")
                        .quantity(1).unitPrice(new BigDecimal("210.00"))
                        .packageContents(List.of(
                                biz.craftline.server.feature.ordermanagement.domain.model.PackageContent.builder()
                                        .itemType("PRODUCT").itemId(2L).name("Tic-Tac Hair Clips").quantity(2).build(),
                                biz.craftline.server.feature.ordermanagement.domain.model.PackageContent.builder()
                                        .itemType("SERVICE").itemId(6L).name("Alterations").quantity(1).build()))
                        .build()))
                .build();

        PdfReader reader = new PdfReader(pdfService.generatePdf(invoice));
        try {
            String text = new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("\\s+", " ");
            assertTrue(text.contains("Package #1 Hair Care Combo"), text);
            assertTrue(text.contains("2 × Tic-Tac Hair Clips (Product)"), text);
            assertTrue(text.contains("1 × Alterations (Service)"), text);
        } finally {
            reader.close();
        }
    }
}
