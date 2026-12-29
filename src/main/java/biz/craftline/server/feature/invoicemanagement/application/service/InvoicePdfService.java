package biz.craftline.server.feature.invoicemanagement.application.service;

import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.model.InvoiceItem;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

@Service
public class InvoicePdfService {

    public byte[] generatePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font normal = FontFactory.getFont(FontFactory.HELVETICA, 11);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);

            document.add(new Paragraph(("BILL_OF_SUPPLY".equals(invoice.getInvoiceKind()) ? "Bill of Supply #" : "Tax Invoice #") + invoice.getId(), titleFont));
            document.add(new Paragraph(" ", normal));
            if (invoice.getSellerName() != null) document.add(new Paragraph("Seller: " + invoice.getSellerName(), normal));
            if (invoice.getSellerGstin() != null) document.add(new Paragraph("Seller GSTIN: " + invoice.getSellerGstin(), normal));
            if (invoice.getSellerAddress() != null) document.add(new Paragraph("Seller address: " + invoice.getSellerAddress(), normal));
            if (invoice.getSellerStateCode() != null) document.add(new Paragraph("Seller state: " + invoice.getSellerStateCode(), normal));
            if (invoice.getPlaceOfSupplyState() != null) document.add(new Paragraph("Place of supply: " + invoice.getPlaceOfSupplyState(), normal));
            if (invoice.getSupplyType() != null) document.add(new Paragraph("Supply type: " + invoice.getSupplyType(), normal));
            document.add(new Paragraph("Order ID: " + invoice.getOrderId(), normal));
            document.add(new Paragraph("Store ID: " + invoice.getStoreId(), normal));
            var billing = invoice.getBillingCustomer();
            if (billing != null) {
                document.add(new Paragraph("Bill to: " + billing.getName(), normal));
                if (billing.getPhone() != null && !billing.getPhone().isBlank())
                    document.add(new Paragraph("Phone: " + billing.getPhone(), normal));
                if (billing.getAddress() != null && !billing.getAddress().isBlank())
                    document.add(new Paragraph("Address: " + billing.getAddress(), normal));
            }
            document.add(new Paragraph("Currency: " + (invoice.getCurrencyCode() == null ? "INR" : invoice.getCurrencyCode()), normal));
            if (invoice.getInvoiceDate() != null) {
                document.add(new Paragraph(
                        "Date: " + invoice.getInvoiceDate().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), normal));
            }
            document.add(new Paragraph("Status: " + invoice.getStatus(), normal));
            document.add(new Paragraph(" ", normal));

            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{2.8f, 0.8f, 1.3f, 1.3f, 2.2f, 1.4f});
            addHeader(table, "Item", headerFont);
            addHeader(table, "Qty", headerFont);
            addHeader(table, "Unit Price", headerFont);
            addHeader(table, "Line Discount", headerFont);
            addHeader(table, "GST", headerFont);
            addHeader(table, "Line Subtotal", headerFont);

            if (invoice.getItems() != null) {
                for (InvoiceItem item : invoice.getItems()) {
                    BigDecimal unit = item.getUnitPrice() != null ? item.getUnitPrice() : BigDecimal.ZERO;
                    BigDecimal line = unit.multiply(BigDecimal.valueOf(item.getQuantity()));
                    table.addCell(new Phrase(itemLabel(item), normal));
                    table.addCell(new Phrase(String.valueOf(item.getQuantity()), normal));
                    table.addCell(new Phrase(unit.toPlainString(), normal));
                    table.addCell(new Phrase(item.getDiscountAmount() == null ? "-" : item.getDiscountAmount().toPlainString(), normal));
                    String gst = item.getGstAmount() == null ? "-" : item.getGstAmount().toPlainString()
                            + ("NONE".equals(item.getGstMode()) ? "" : " (" + item.getGstRate().stripTrailingZeros().toPlainString()
                            + "% " + item.getGstMode().toLowerCase(java.util.Locale.ROOT) + ")");
                    if (item.getCgstRate() != null && item.getSgstRate() != null) {
                        gst += " CGST " + item.getCgstRate().stripTrailingZeros().toPlainString() + "% + SGST/UTGST "
                                + item.getSgstRate().stripTrailingZeros().toPlainString() + "%";
                    }
                    table.addCell(new Phrase(gst, normal));
                    table.addCell(new Phrase(line.toPlainString(), normal));
                }
            }

            document.add(table);
            document.add(new Paragraph(" ", normal));
            BigDecimal total = invoice.getTotalAmount() != null ? invoice.getTotalAmount() : BigDecimal.ZERO;
            if (invoice.getSubtotal() != null) document.add(new Paragraph("Subtotal: " + invoice.getSubtotal().toPlainString(), normal));
            if (invoice.getDiscountAmount() != null) document.add(new Paragraph("Discounts: " + invoice.getDiscountAmount().toPlainString(), normal));
            if (invoice.getGstAmount() != null && invoice.getGstExtra() != null) {
                document.add(new Paragraph("GST included: " + invoice.getGstAmount().subtract(invoice.getGstExtra()).toPlainString(), normal));
                document.add(new Paragraph("GST extra: " + invoice.getGstExtra().toPlainString(), normal));
            }
            if (invoice.getTaxableValue() != null) document.add(new Paragraph("Taxable value: " + invoice.getTaxableValue().toPlainString(), normal));
            if (invoice.getTcsAmount() != null) document.add(new Paragraph("TCS: " + invoice.getTcsAmount().toPlainString(), normal));
            if (invoice.getSellerSettlement() != null) document.add(new Paragraph("Seller settlement: " + invoice.getSellerSettlement().toPlainString(), normal));
            document.add(new Paragraph("Total: " + total.toPlainString(), headerFont));

            document.close();
            return out.toByteArray();
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to generate invoice PDF", e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate invoice PDF", e);
        }
    }

    private String itemLabel(InvoiceItem item) {
        Long type = item.getItemType();
        String kind = type == null ? "Item" : switch (type.intValue()) {
            case 1 -> "Product";
            case 2 -> "Virtual product";
            case 3 -> "Service";
            case 4 -> "Package";
            default -> "Item";
        };
        if ("Delivery fee".equals(item.getItemName())) return "Delivery fee";
        String label = kind + " #" + item.getProductId();
        if (item.getItemName() != null && !item.getItemName().isBlank()) {
            label += "\n" + item.getItemName();
        }
        if (item.getHsnSac() != null && !item.getHsnSac().isBlank()) {
            label += "\nHSN/SAC " + item.getHsnSac();
        }
        if (item.getPackageContents() != null) {
            for (var content : item.getPackageContents()) {
                String contentKind = "SERVICE".equals(content.getItemType()) ? "Service" : "Product";
                int qty = content.getQuantity() == null ? 1 : content.getQuantity();
                String name = content.getName() == null || content.getName().isBlank()
                        ? contentKind + " #" + content.getItemId()
                        : content.getName();
                label += "\n  " + qty + " × " + name + " (" + contentKind + ")";
            }
        }
        return label;
    }

    private void addHeader(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(230, 230, 230));
        table.addCell(cell);
    }
}
