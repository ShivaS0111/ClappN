package biz.craftline.server.feature.paymentmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Data
@Entity
@Table(name = "payment_info")
public class PaymentInfoEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column
    private String paymentMethod;

    @Column
    private Double amount;

    @Column(name = "cash_received_minor")
    private Long cashReceivedMinor;

    @Column
    private String status;

    public boolean isCash() {
        return "CASH".equalsIgnoreCase(paymentMethod);
    }

    public boolean isCredit() {
        return "CREDIT".equalsIgnoreCase(paymentMethod);
    }

    public boolean isPaidInFull(BigDecimal payable) {
        return biz.craftline.server.feature.paymentmanagement.application.PaymentStatuses.isCompleted(status)
                && payable != null && payable.signum() >= 0
                && amount != null && Double.isFinite(amount)
                && BigDecimal.valueOf(amount).compareTo(payable.setScale(2, RoundingMode.HALF_UP)) == 0;
    }

    // Getters and setters
    // ...
}

