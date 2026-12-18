import { Product } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { InfinityHubBridge, OfflineBillQueueRow } from '../native/InfinityHubBridge';

export const offlineQueueService = {
  async cacheCatalog(tenantId: string, products: Product[]): Promise<number> {
    if (!tenantId || !products.length) return 0;
    return InfinityHubBridge.sqlite.upsertProducts(tenantId, products);
  },

  async loadCachedCatalog(tenantId: string): Promise<Product[]> {
    const rows = await InfinityHubBridge.sqlite.getCachedProducts(tenantId);
    const out: Product[] = [];
    for (const row of rows) {
      try {
        const parsed = JSON.parse(row.payloadJson);
        parsed.stockQuantity = row.stockQuantity;
        out.push(parsed);
      } catch {
        // ignore malformed row
      }
    }
    return out;
  },

  async enqueueOfflineBill(
    tenantId: string,
    clientUuid: string,
    checkoutPayload: any
  ): Promise<{ signatureHash: string }> {
    const serialized = JSON.stringify({ clientUuid, ...checkoutPayload });
    const sig = await InfinityHubBridge.signReceiptPayload(serialized);
    await InfinityHubBridge.sqlite.enqueueOfflineBill(
      clientUuid,
      tenantId,
      serialized,
      sig.sha256,
      new Date().toISOString()
    );

    // Decrement cached local stock immediately for offline accuracy
    if (Array.isArray(checkoutPayload.items)) {
      for (const item of checkoutPayload.items) {
        await InfinityHubBridge.sqlite.decrementLocalStock(
          tenantId,
          item.productId,
          Number(item.quantity || 1)
        );
      }
    }

    return { signatureHash: sig.sha256 };
  },

  async getPendingBills(tenantId: string): Promise<OfflineBillQueueRow[]> {
    return InfinityHubBridge.sqlite.getPendingBills(tenantId);
  },

  async flushPendingBills(tenantId: string): Promise<{ synced: number; remaining: number }> {
    const pending = await InfinityHubBridge.sqlite.getPendingBills(tenantId);
    let synced = 0;

    for (const row of pending) {
      try {
        const payload = JSON.parse(row.payloadJson);
        await apiClient.pos.checkout(tenantId, {
          ...payload,
          clientUuid: row.clientUuid
        });
        await InfinityHubBridge.sqlite.markBillSynced(row.clientUuid);
        synced += 1;
      } catch (err: any) {
        await InfinityHubBridge.sqlite.markBillFailed(
          row.clientUuid,
          err?.message || 'Sync deferred'
        );
      }
    }

    const remainingRows = await InfinityHubBridge.sqlite.getPendingBills(tenantId);
    return { synced, remaining: remainingRows.length };
  }
};
