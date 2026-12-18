package com.infinityhub.api.inventory;

import com.infinityhub.api.common.ApiException;
import com.infinityhub.api.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
class ConcurrentStockDeductionTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private StockLedgerRepository stockLedgerRepository;

    @AfterEach
    void cleanupTenantContext() {
        TenantContext.clear();
    }

    @Test
    void mockitoUnitTestRejectsNegativeStockAndLogsLedger() {
        ProductRepository prodRepo = Mockito.mock(ProductRepository.class);
        InventoryRepository invRepo = Mockito.mock(InventoryRepository.class);
        CategoryRepository catRepo = Mockito.mock(CategoryRepository.class);
        SupplierRepository supRepo = Mockito.mock(SupplierRepository.class);
        PurchaseRepository purRepo = Mockito.mock(PurchaseRepository.class);
        StockLedgerRepository ledRepo = Mockito.mock(StockLedgerRepository.class);

        InventoryService unitService = new InventoryService(
                prodRepo, invRepo, catRepo, supRepo, purRepo, ledRepo);

        ProductEntity sample = new ProductEntity();
        sample.setId("p-1");
        sample.setTenantId("t-1");
        sample.setName("Test Item");
        sample.setCostPrice(new BigDecimal("10"));
        sample.setSellingPrice(new BigDecimal("15"));
        sample.setStockQuantity(3);
        sample.setMinimumStock(1);

        when(prodRepo.findById("p-1")).thenReturn(Optional.of(sample));
        when(invRepo.findByProductIdAndWarehouseCode("p-1", "MAIN")).thenReturn(Optional.empty());
        when(ledRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Exceeding available stock fails cleanly without saving
        assertThatThrownBy(() -> unitService.applyStockDelta(
                "p-1", -5, StockLedgerEntity.MovementType.SALE_OUT,
                "Oversell", "ord-1", "u-1", "Cashier"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Insufficient stock");

        verify(prodRepo, never()).saveAndFlush(any());

        // Valid deduction writes accurate ledger movement
        StockLedgerEntity ledger = unitService.applyStockDelta(
                "p-1", -2, StockLedgerEntity.MovementType.SALE_OUT,
                "Sale", "ord-2", "u-1", "Cashier");

        assertThat(ledger.getPreviousQuantity()).isEqualTo(3);
        assertThat(ledger.getNewQuantity()).isEqualTo(1);
        assertThat(ledger.getQuantityChange()).isEqualTo(-2);
        verify(ledRepo, times(1)).save(any(StockLedgerEntity.class));
    }

    @Test
    void concurrentDeductionsPreserveStockIntegrityViaOptimisticLocking() throws Exception {
        String tenantId = "tenant-abc-supermarket";
        String productId = "prod-abc-2"; // Aashirvaad Atta 10kg (initial 18)

        TenantContext.setTenantId(tenantId);
        int initialStock = productRepository.findById(productId).orElseThrow().getStockQuantity();
        TenantContext.clear();

        int threadCount = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger optimisticConflicts = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            final int idx = i;
            futures.add(executor.submit(() -> {
                TenantContext.setTenantId(tenantId);
                ready.countDown();
                try {
                    start.await();
                    inventoryService.applyStockDelta(
                            productId,
                            -1,
                            StockLedgerEntity.MovementType.SALE_OUT,
                            "Concurrent checkout #" + idx,
                            "ord-conc-" + idx,
                            "usr-abc-staff",
                            "Manoj Kumar"
                    );
                    succeeded.incrementAndGet();
                } catch (OptimisticLockingFailureException ex) {
                    optimisticConflicts.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    TenantContext.clear();
                }
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        TenantContext.setTenantId(tenantId);
        int finalStock = productRepository.findById(productId).orElseThrow().getStockQuantity();
        List<StockLedgerEntity> ledgerEntries = stockLedgerRepository.findByProductIdOrderByCreatedAtDesc(productId);
        TenantContext.clear();

        // Final stock must strictly equal initialStock - succeededCount (zero lost updates!)
        assertThat(succeeded.get()).isGreaterThanOrEqualTo(1);
        assertThat(succeeded.get() + optimisticConflicts.get()).isEqualTo(threadCount);
        assertThat(finalStock).isEqualTo(initialStock - succeeded.get());
        assertThat(ledgerEntries.size()).isGreaterThanOrEqualTo(succeeded.get());
    }
}
