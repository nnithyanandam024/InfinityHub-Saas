package com.infinityhub.api.pos;

import com.infinityhub.api.common.BaseTenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "register_shifts")
public class RegisterShiftEntity extends BaseTenantEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "register_id", nullable = false, length = 64)
    private String registerId = "REG-01";

    @Column(name = "cashier_id", nullable = false, length = 64)
    private String cashierId;

    @Column(name = "cashier_name", nullable = false, length = 120)
    private String cashierName;

    @Column(nullable = false, length = 20)
    private String status = "open";

    @Column(name = "starting_float", nullable = false, precision = 12, scale = 2)
    private BigDecimal startingFloat = BigDecimal.ZERO;

    @Column(name = "cash_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashSales = BigDecimal.ZERO;

    @Column(name = "upi_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal upiSales = BigDecimal.ZERO;

    @Column(name = "card_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal cardSales = BigDecimal.ZERO;

    @Column(name = "credit_khata_sales", nullable = false, precision = 12, scale = 2)
    private BigDecimal creditKhataSales = BigDecimal.ZERO;

    @Column(name = "cash_in", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashIn = BigDecimal.ZERO;

    @Column(name = "cash_out", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashOut = BigDecimal.ZERO;

    @Column(name = "expected_cash_in_drawer", nullable = false, precision = 12, scale = 2)
    private BigDecimal expectedCashInDrawer = BigDecimal.ZERO;

    @Column(name = "actual_cash_counted", precision = 12, scale = 2)
    private BigDecimal actualCashCounted;

    @Column(name = "cash_variance", precision = 12, scale = 2)
    private BigDecimal cashVariance;

    @Column(name = "total_transactions", nullable = false)
    private Integer totalTransactions = 0;

    @Column(name = "void_count", nullable = false)
    private Integer voidCount = 0;

    @Column(name = "no_sale_drawer_pop_count", nullable = false)
    private Integer noSaleDrawerPopCount = 0;

    @Column(name = "closed_by", length = 120)
    private String closedBy;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "start_time", nullable = false)
    private Instant startTime = Instant.now();

    @Column(name = "end_time")
    private Instant endTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRegisterId() { return registerId; }
    public void setRegisterId(String registerId) { this.registerId = registerId; }
    public String getCashierId() { return cashierId; }
    public void setCashierId(String cashierId) { this.cashierId = cashierId; }
    public String getCashierName() { return cashierName; }
    public void setCashierName(String cashierName) { this.cashierName = cashierName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getStartingFloat() { return startingFloat; }
    public void setStartingFloat(BigDecimal startingFloat) { this.startingFloat = startingFloat; }
    public BigDecimal getCashSales() { return cashSales; }
    public void setCashSales(BigDecimal cashSales) { this.cashSales = cashSales; }
    public BigDecimal getUpiSales() { return upiSales; }
    public void setUpiSales(BigDecimal upiSales) { this.upiSales = upiSales; }
    public BigDecimal getCardSales() { return cardSales; }
    public void setCardSales(BigDecimal cardSales) { this.cardSales = cardSales; }
    public BigDecimal getCreditKhataSales() { return creditKhataSales; }
    public void setCreditKhataSales(BigDecimal creditKhataSales) { this.creditKhataSales = creditKhataSales; }
    public BigDecimal getCashIn() { return cashIn; }
    public void setCashIn(BigDecimal cashIn) { this.cashIn = cashIn; }
    public BigDecimal getCashOut() { return cashOut; }
    public void setCashOut(BigDecimal cashOut) { this.cashOut = cashOut; }
    public BigDecimal getExpectedCashInDrawer() { return expectedCashInDrawer; }
    public void setExpectedCashInDrawer(BigDecimal expectedCashInDrawer) { this.expectedCashInDrawer = expectedCashInDrawer; }
    public BigDecimal getActualCashCounted() { return actualCashCounted; }
    public void setActualCashCounted(BigDecimal actualCashCounted) { this.actualCashCounted = actualCashCounted; }
    public BigDecimal getCashVariance() { return cashVariance; }
    public void setCashVariance(BigDecimal cashVariance) { this.cashVariance = cashVariance; }
    public Integer getTotalTransactions() { return totalTransactions; }
    public void setTotalTransactions(Integer totalTransactions) { this.totalTransactions = totalTransactions; }
    public Integer getVoidCount() { return voidCount; }
    public void setVoidCount(Integer voidCount) { this.voidCount = voidCount; }
    public Integer getNoSaleDrawerPopCount() { return noSaleDrawerPopCount; }
    public void setNoSaleDrawerPopCount(Integer noSaleDrawerPopCount) { this.noSaleDrawerPopCount = noSaleDrawerPopCount; }
    public String getClosedBy() { return closedBy; }
    public void setClosedBy(String closedBy) { this.closedBy = closedBy; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }
    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }
}
