import { Purchase } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export const purchaseService = {
  async getPurchases(tenantId: string): Promise<Purchase[]> {
    return apiClient.inventory.getPurchases(tenantId);
  },

  async createPurchase(
    tenantId: string,
    purchaseData: Omit<Purchase, 'id' | 'tenantId' | 'createdAt'>,
    _user: { id: string; name: string }
  ): Promise<Purchase> {
    return apiClient.inventory.createPurchase(tenantId, purchaseData);
  },

  async getPurchaseById(tenantId: string, purchaseId: string): Promise<Purchase | null> {
    const list = await apiClient.inventory.getPurchases(tenantId);
    return list.find((p: Purchase) => p.id === purchaseId) || null;
  },

  async deletePurchase(tenantId: string, purchaseId: string, _user: { id: string; name: string }): Promise<void> {
    await apiClient.inventory.deletePurchase(tenantId, purchaseId);
  }
};
