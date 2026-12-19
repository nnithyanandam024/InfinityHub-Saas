import { Supplier } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export const supplierService = {
  async getSuppliers(tenantId: string): Promise<Supplier[]> {
    return apiClient.inventory.getSuppliers(tenantId);
  },

  async createSupplier(tenantId: string, data: Omit<Supplier, 'id' | 'tenantId' | 'createdAt' | 'updatedAt'>): Promise<Supplier> {
    return apiClient.inventory.createSupplier(tenantId, data);
  },

  async updateSupplier(tenantId: string, supplierId: string, updates: Partial<Supplier>): Promise<Supplier> {
    return apiClient.inventory.updateSupplier(tenantId, supplierId, updates);
  },

  async deleteSupplier(tenantId: string, supplierId: string): Promise<void> {
    await apiClient.inventory.deleteSupplier(tenantId, supplierId);
  }
};
