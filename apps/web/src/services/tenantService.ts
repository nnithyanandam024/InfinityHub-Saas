import { Tenant } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { mockStore } from '../data/mockStore';

function isNetworkOfflineError(err: unknown): boolean {
  if (!(err instanceof Error)) return false;
  const msg = err.message.toLowerCase();
  return msg.includes('failed to fetch') || msg.includes('networkerror');
}

function normalizeBackendTenant(t: any): Tenant {
  let parsedModules: string[] = t.subscribedModules || t.activeModules || [];
  if ((!parsedModules || parsedModules.length === 0) && typeof t.activeModulesJson === 'string') {
    try { parsedModules = JSON.parse(t.activeModulesJson); } catch { parsedModules = []; }
  }
  let parsedSettings: any = t.settings;
  if (!parsedSettings && typeof t.settingsJson === 'string') {
    try { parsedSettings = JSON.parse(t.settingsJson); } catch { parsedSettings = undefined; }
  }
  return {
    ...t,
    activeModules: parsedModules,
    settings: parsedSettings || {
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
  };
}

export const tenantService = {
  async getTenants(): Promise<Tenant[]> {
    const list = await apiClient.admin.getTenants();
    return list.map(normalizeBackendTenant);
  },

  async getTenantById(id: string): Promise<Tenant | null> {
    try {
      const storeData = await apiClient.inventory.getStoreData(id);
      if (storeData?.tenant) return normalizeBackendTenant(storeData.tenant);
      return null;
    } catch {
      const adminTenant = await apiClient.admin.getTenantById(id);
      return adminTenant ? normalizeBackendTenant(adminTenant) : null;
    }
  },

  async updateTenantPlatformSettings(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    if (!updates.status) {
      throw new Error('Only tenant status updates are supported via platform endpoint');
    }
    const res = await apiClient.admin.updateTenantStatus(id, updates.status);
    return normalizeBackendTenant(res);
  },

  async toggleTenantModule(id: string, moduleId: string, enabled: boolean): Promise<Tenant> {
    const res = await apiClient.admin.toggleModule(id, moduleId, enabled);
    return normalizeBackendTenant(res);
  },

  async updateBusinessSettings(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    const updated = await apiClient.inventory.updateSettings(id, {
      name: updates.name,
      email: updates.email,
      phone: updates.phone,
      address: updates.address,
      settings: updates.settings as any
    });
    return normalizeBackendTenant(updated);
  },

  async updateTenant(id: string, updates: Partial<Tenant>): Promise<Tenant> {
    return this.updateBusinessSettings(id, updates);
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
    return normalizeBackendTenant(created);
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
