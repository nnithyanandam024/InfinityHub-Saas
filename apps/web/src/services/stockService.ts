import { Product, StockMovement } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { mockStore } from '../data/mockStore';

function mapLedgerType(type: string): StockMovement['type'] {
  switch (type) {
    case 'PURCHASE_IN': return 'purchase';
    case 'SALE_OUT': return 'sale';
    case 'RETURN': return 'correction';
    case 'ADJUSTMENT': return 'adjustment_increase';
    default: return (type as StockMovement['type']) || 'correction';
  }
}

export const stockService = {
  async getStockOverview(tenantId: string): Promise<Product[]> {
    try {
      return await apiClient.inventory.getProducts(tenantId);
    } catch {
      return mockStore.getProducts(tenantId);
    }
  },

  async getStockMovements(tenantId: string, productId?: string): Promise<StockMovement[]> {
    try {
      const list = await apiClient.inventory.getStockMovements(tenantId);
      const mapped: StockMovement[] = list.map((m: any) => ({
        id: m.id,
        tenantId: m.tenantId,
        productId: m.productId,
        productName: m.productName,
        type: mapLedgerType(m.movementType || m.type),
        quantityChange: m.quantityChange,
        previousStock: m.previousQuantity ?? m.previousStock ?? 0,
        newStock: m.newQuantity ?? m.newStock ?? 0,
        reason: m.reason,
        referenceId: m.referenceId,
        performedByUserId: m.performedByUserId,
        performedByUserName: m.performedByUserName,
        createdAt: m.createdAt
      }));
      return productId ? mapped.filter(m => m.productId === productId) : mapped;
    } catch {
      return mockStore.getStockMovements(tenantId, productId);
    }
  },

  async adjustStock(
    tenantId: string,
    productId: string,
    adjustment: {
      adjustmentType: 'increase' | 'decrease' | 'damage' | 'correction';
      quantity: number;
      reason: string;
      userId: string;
      userName: string;
    }
  ): Promise<{ product: Product; movement: StockMovement }> {
    try {
      const products = await apiClient.inventory.getProducts(tenantId);
      const current = products.find(p => p.id === productId);
      if (current) {
        let newStock = current.stockQuantity;
        if (adjustment.adjustmentType === 'increase') newStock += adjustment.quantity;
        else if (adjustment.adjustmentType === 'decrease' || adjustment.adjustmentType === 'damage') {
          newStock = Math.max(0, newStock - adjustment.quantity);
        } else {
          newStock = Math.max(0, adjustment.quantity);
        }
        const res = await apiClient.inventory.adjustStock(tenantId, productId, newStock, adjustment.reason);
        return {
          product: res.product,
          movement: {
            ...res.movement,
            type: mapLedgerType((res.movement as any).movementType || res.movement.type),
            previousStock: (res.movement as any).previousQuantity ?? res.movement.previousStock,
            newStock: (res.movement as any).newQuantity ?? res.movement.newStock
          }
        };
      }
    } catch (err: any) {
      if (err?.message && !err.message.toLowerCase().includes('failed to fetch')) {
        throw err;
      }
    }
    return mockStore.adjustStock(tenantId, productId, adjustment);
  }
};
