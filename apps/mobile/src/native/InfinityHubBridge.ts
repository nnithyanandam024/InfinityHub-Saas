import { NativeModules, Platform } from 'react-native';

export interface ReceiptSignatureResult {
  sha256: string;
  sealedCipherBase64: string;
  algorithm: string;
}

export interface ThermalPrinterDevice {
  name: string;
  address: string;
}

export interface CachedProductRow {
  payloadJson: string;
  stockQuantity: number;
}

export interface OfflineBillQueueRow {
  clientUuid: string;
  tenantId: string;
  payloadJson: string;
  status: 'PENDING_SYNC' | 'SYNCING' | 'SYNCED' | 'FAILED';
  signatureHash: string;
  retryCount: number;
  createdAt: string;
}

const { InfinityHubPosBridge, OfflineSqliteModule } = NativeModules as {
  InfinityHubPosBridge?: {
    signReceiptPayload(payloadJson: string): Promise<ReceiptSignatureResult>;
    verifyReceiptSignature(payloadJson: string, expectedSha256: string): Promise<boolean>;
    listBondedThermalPrinters(): Promise<ThermalPrinterDevice[]>;
    buildEscPosPreview(receiptData: Record<string, any>): Promise<{ byteLength: number; base64: string }>;
    printEscPosReceipt(macAddress: string, receiptData: Record<string, any>): Promise<{ printed: boolean; bytesSent: number }>;
  };
  OfflineSqliteModule?: {
    upsertProducts(tenantId: string, products: any[]): Promise<number>;
    getCachedProducts(tenantId: string): Promise<CachedProductRow[]>;
    findProductByBarcode(tenantId: string, barcode: string): Promise<CachedProductRow | null>;
    decrementLocalStock(tenantId: string, productId: string, quantity: number): Promise<boolean>;
    enqueueOfflineBill(clientUuid: string, tenantId: string, payloadJson: string, signatureHash: string, createdAt: string): Promise<string>;
    getPendingBills(tenantId: string): Promise<OfflineBillQueueRow[]>;
    markBillSynced(clientUuid: string): Promise<boolean>;
    markBillFailed(clientUuid: string, errorMessage: string): Promise<boolean>;
  };
};

// In-memory fallback when running outside Android native shell (e.g., unit tests / iOS simulator without native bridge)
const memProducts = new Map<string, Map<string, { payloadJson: string; stockQuantity: number }>>();
const memBills = new Map<string, OfflineBillQueueRow>();

export const InfinityHubBridge = {
  isNativeAndroidAvailable(): boolean {
    return Platform.OS === 'android' && Boolean(InfinityHubPosBridge && OfflineSqliteModule);
  },

  async signReceiptPayload(payloadJson: string): Promise<ReceiptSignatureResult> {
    if (InfinityHubPosBridge) {
      return InfinityHubPosBridge.signReceiptPayload(payloadJson);
    }
    // Lightweight JS fallback for non-Android dev environments
    let hash = 0;
    for (let i = 0; i < payloadJson.length; i++) {
      hash = ((hash << 5) - hash + payloadJson.charCodeAt(i)) | 0;
    }
    return {
      sha256: `fallback-${Math.abs(hash).toString(16).padStart(16, '0')}`,
      sealedCipherBase64: '',
      algorithm: 'JS-FALLBACK'
    };
  },

  async listBondedThermalPrinters(): Promise<ThermalPrinterDevice[]> {
    if (InfinityHubPosBridge) {
      return InfinityHubPosBridge.listBondedThermalPrinters();
    }
    return [];
  },

  async buildEscPosPreview(receiptData: Record<string, any>): Promise<{ byteLength: number; base64: string }> {
    if (InfinityHubPosBridge) {
      return InfinityHubPosBridge.buildEscPosPreview(receiptData);
    }
    return { byteLength: JSON.stringify(receiptData).length, base64: '' };
  },

  async printEscPosReceipt(macAddress: string, receiptData: Record<string, any>) {
    if (InfinityHubPosBridge) {
      return InfinityHubPosBridge.printEscPosReceipt(macAddress, receiptData);
    }
    return { printed: false, bytesSent: 0 };
  },

  sqlite: {
    async upsertProducts(tenantId: string, products: any[]): Promise<number> {
      const prepared = products.map((p) => ({
        id: p.id,
        sku: p.sku || '',
        barcode: p.barcode || '',
        name: p.name || '',
        sellingPrice: Number(p.sellingPrice || 0),
        taxRate: Number(p.taxRate ?? 5),
        stockQuantity: Number(p.stockQuantity || 0),
        unit: p.unit || 'pcs',
        categoryId: p.categoryId || '',
        updatedAt: p.updatedAt || new Date().toISOString(),
        payloadJson: JSON.stringify(p)
      }));
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.upsertProducts(tenantId, prepared);
      }
      const bucket = memProducts.get(tenantId) || new Map();
      prepared.forEach((p) => bucket.set(p.id, { payloadJson: p.payloadJson, stockQuantity: p.stockQuantity }));
      memProducts.set(tenantId, bucket);
      return prepared.length;
    },

    async getCachedProducts(tenantId: string): Promise<CachedProductRow[]> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.getCachedProducts(tenantId);
      }
      return Array.from((memProducts.get(tenantId) || new Map()).values());
    },

    async decrementLocalStock(tenantId: string, productId: string, quantity: number): Promise<boolean> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.decrementLocalStock(tenantId, productId, quantity);
      }
      const row = memProducts.get(tenantId)?.get(productId);
      if (row) {
        row.stockQuantity = Math.max(0, row.stockQuantity - quantity);
      }
      return true;
    },

    async enqueueOfflineBill(
      clientUuid: string,
      tenantId: string,
      payloadJson: string,
      signatureHash: string,
      createdAt: string
    ): Promise<string> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.enqueueOfflineBill(clientUuid, tenantId, payloadJson, signatureHash, createdAt);
      }
      memBills.set(clientUuid, {
        clientUuid,
        tenantId,
        payloadJson,
        status: 'PENDING_SYNC',
        signatureHash,
        retryCount: 0,
        createdAt
      });
      return clientUuid;
    },

    async getPendingBills(tenantId: string): Promise<OfflineBillQueueRow[]> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.getPendingBills(tenantId);
      }
      return Array.from(memBills.values()).filter(
        (b) => b.tenantId === tenantId && (b.status === 'PENDING_SYNC' || b.status === 'FAILED')
      );
    },

    async markBillSynced(clientUuid: string): Promise<boolean> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.markBillSynced(clientUuid);
      }
      const bill = memBills.get(clientUuid);
      if (bill) bill.status = 'SYNCED';
      return true;
    },

    async markBillFailed(clientUuid: string, errorMessage: string): Promise<boolean> {
      if (OfflineSqliteModule) {
        return OfflineSqliteModule.markBillFailed(clientUuid, errorMessage);
      }
      const bill = memBills.get(clientUuid);
      if (bill) {
        bill.status = 'FAILED';
        bill.retryCount += 1;
      }
      return true;
    }
  }
};
