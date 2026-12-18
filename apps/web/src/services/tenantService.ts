import { Tenant } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { mockStore } from '../data/mockStore';

function isNetworkOfflineError(err: unknown): boolean {
  if (!(err instanceof Error)) return false;
  const msg = err.message.toLowerCase();
  return msg.includes('failed to fetch') || msg.includes('networkerror');
}

export const tenantService = {
  async getTenants(): Promise<Tenant[]> {
    try {
      const list = await apiClient.admin.getTenants();
      return list.map((t: any) => ({
        ...t,
        activeModules: t.subscribedModules || t.activeModules || [],
        settings: t.settings || {
          currency: 'INR',
          currencySymbol: '₹',
          dateFormat: 'DD/MM/YYYY',
          timeZone: 'Asia/Kolkata',
          taxRate: 5,
          enableBarcodeScanning: true,
          lowStockThresholdDefault: 10
        },
        usage: {
          productsCount: t.productsCount || 0,
          maxProductsQuota: t.maxProductsQuota || 5000,
          usersCount: t.usersCount || 1,
          maxUsersQuota: t.maxUsersQuota || 10,
          storageUsedMb: 24,
          maxStorageQuotaMb: 1024,
          lastActiveAt: t.createdAt || new Date().toISOString()
        },
        updatedAt: t.updatedAt || t.createdAt
      }));
    } catch (err) {
      if (!isNetworkOfflineError(err)) {
        // Return mock list if non-admin calls tenantService in UI, unless strictly blocked
        return mockStore.getTenants();
      }
      return mockStore.getTenants();
    }
  },

  async getTenantById(id: string): Promise<Tenant | null> {
    try {
      const t = await apiClient.admin.getTenantById(id);
      if (t) return t;
    } catch {
      // fallback
    }
    const tenant = mockStore.getTenant(id);
    return tenant || null;
  },

  async updateTenantPlatformSettings(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    try {
      if (updates.status) {
        const res = await apiClient.admin.updateTenantStatus(id, updates.status);
        try { mockStore.updateTenantPlatformSettings(id, updates); } catch {}
        return res;
      }
    } catch (err) {
      if (!isNetworkOfflineError(err)) throw err;
    }
    return mockStore.updateTenantPlatformSettings(id, updates);
  },

  async updateBusinessSettings(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    return mockStore.updateTenantBusinessSettings(id, updates);
  },

  async updateTenant(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    return mockStore.updateTenantBusinessSettings(id, updates);
  },

  async provisionTenant(payload: {
    name: string;
    ownerName: string;
    email: string;
    phone: string;
    applicationId: 'inventory' | 'pos' | 'restaurant' | 'employee' | 'appointment';
    applicationName?: string;
    planId: string;
    planName?: string;
    password?: string;
  }): Promise<Tenant> {
    try {
      const slug = payload.name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
      const created = await apiClient.admin.provisionTenant({
        name: payload.name,
        slug,
        applicationId: payload.applicationId,
        applicationName: payload.applicationName || payload.applicationId,
        planId: payload.planId,
        ownerName: payload.ownerName,
        email: payload.email,
        phone: payload.phone,
        ownerPassword: payload.password || 'password123'
      });
      return created;
    } catch (err) {
      if (!isNetworkOfflineError(err)) throw err;
      return mockStore.provisionTenant(payload);
    }
  },

  async getAppBranding(tenantId: string) {
    return mockStore.getAppBranding(tenantId);
  },

  async updateAppBranding(tenantId: string, updates: any) {
    return mockStore.updateAppBranding(tenantId, updates);
  },

  async buildApk(tenantId: string, updates: any) {
    return mockStore.updateAppBranding(tenantId, updates);
  },

  getApkDownloadUrl(tenantId: string): string {
    return `${apiClient.getBaseUrl()}/api/v1/tenants/${tenantId}/apk`;
  }
};
