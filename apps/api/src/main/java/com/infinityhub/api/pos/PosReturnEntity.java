package com.infinityhub.api.pos;

import com.infinityhub.api.common.BaseTenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "pos_returns")
public class PosReturnEntity extends BaseTenantEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "original_invoice_id", nullable = false, length = 64)
    private String originalInvoiceId;

    @Column(name = "original_invoice_number", nullable = false, length = 64)
    private String originalInvoiceNumber;

    @Column(name = "credit_note_number", nullable = false, length = 64)
    private String creditNoteNumber;

    @Column(name = "cashier_id", nullable = false, length = 64)
    private String cashierId;

    @Column(name = "cashier_name", nullable = false, length = 120)
    private String cashierName;

    @Column(name = "manager_approved_by", length = 120)
    private String managerApprovedBy;

    @Column(name = "returned_items_json", nullable = false, columnDefinition = "TEXT")
    private String returnedItemsJson = "[]";

    @Column(name = "total_refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalRefundAmount = BigDecimal.ZERO;

    @Column(name = "refund_method", nullable = false, length = 30)
    private String refundMethod = "cash";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOriginalInvoiceId() { return originalInvoiceId; }
    public void setOriginalInvoiceId(String originalInvoiceId) { this.originalInvoiceId = originalInvoiceId; }
    public String getOriginalInvoiceNumber() { return originalInvoiceNumber; }
    public void setOriginalInvoiceNumber(String originalInvoiceNumber) { this.originalInvoiceNumber = originalInvoiceNumber; }
    public String getCreditNoteNumber() { return creditNoteNumber; }
    public void setCreditNoteNumber(String creditNoteNumber) { this.creditNoteNumber = creditNoteNumber; }
    public String getCashierId() { return cashierId; }
    public void setCashierId(String cashierId) { this.cashierId = cashierId; }
    public String getCashierName() { return cashierName; }
    public void setCashierName(String cashierName) { this.cashierName = cashierName; }
    public String getManagerApprovedBy() { return managerApprovedBy; }
    public void setManagerApprovedBy(String managerApprovedBy) { this.managerApprovedBy = managerApprovedBy; }
    public String getReturnedItemsJson() { return returnedItemsJson; }
    public void setReturnedItemsJson(String returnedItemsJson) { this.returnedItemsJson = returnedItemsJson; }
    public BigDecimal getTotalRefundAmount() { return totalRefundAmount; }
    public void setTotalRefundAmount(BigDecimal totalRefundAmount) { this.totalRefundAmount = totalRefundAmount; }
    public String getRefundMethod() { return refundMethod; }
    public void setRefundMethod(String refundMethod) { this.refundMethod = refundMethod; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
