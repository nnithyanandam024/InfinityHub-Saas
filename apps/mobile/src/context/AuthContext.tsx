import React, { createContext, useContext, useState } from 'react';
import { Role } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export interface AuthUser {
  id: string;
  name: string;
  email: string;
  role: Role;
  tenantId: string;
  tenantName: string;
}

export interface DemoPersona {
  key: string;
  name: string;
  email: string;
  role: Role;
  roleLabel: string;
  tenantId: string;
  tenantName: string;
  appId: 'inventory' | 'pos' | 'restaurant';
  appLabel: string;
  icon: 'package' | 'cart' | 'utensils';
  accentColor: string;
  description: string;
  features: string[];
}

export const DEMO_PERSONAS: DemoPersona[] = [
  {
    key: 'abc-supermarket-owner',
    name: 'Rajesh Sharma',
    email: 'rajesh@abcsupermarket.in',
    role: 'TENANT_OWNER',
    roleLabel: 'Store Owner',
    tenantId: 'tenant-abc-supermarket',
    tenantName: 'ABC Supermarket',
    appId: 'inventory',
    appLabel: 'Inventory Management',
    icon: 'package',
    accentColor: '#2563EB',
    description: 'FMCG & grocery stock, purchase orders, and supplier catalogs',
    features: ['Multi-unit inventory', 'Purchase receipts', 'Barcode lookup', 'Stocktake audits']
  },
  {
    key: 'abc-supermarket-manager',
    name: 'Kavitha Nair',
    email: 'kavitha@abcsupermarket.in',
    role: 'MANAGER',
    roleLabel: 'Store Manager',
    tenantId: 'tenant-abc-supermarket',
    tenantName: 'ABC Supermarket',
    appId: 'inventory',
    appLabel: 'Inventory Management',
    icon: 'package',
    accentColor: '#2563EB',
    description: 'Catalog updates, inward purchases, stock adjustments & valuation',
    features: ['Catalog CRUD', 'Stock adjustments', 'Purchase receipts']
  },
  {
    key: 'abc-supermarket-staff',
    name: 'Manoj Verma',
    email: 'manoj@abcsupermarket.in',
    role: 'STAFF',
    roleLabel: 'Store Staff',
    tenantId: 'tenant-abc-supermarket',
    tenantName: 'ABC Supermarket',
    appId: 'inventory',
    appLabel: 'Inventory Management',
    icon: 'package',
    accentColor: '#2563EB',
    description: 'Read-only catalog lookup and barcode stock check',
    features: ['Product lookup', 'Stock visibility']
  },
  {
    key: 'city-retail-owner',
    name: 'Arvind Singhal',
    email: 'arvind@cityretailtools.com',
    role: 'TENANT_OWNER',
    roleLabel: 'Store Owner',
    tenantId: 'tenant-city-retail',
    tenantName: 'City Retail Hardware',
    appId: 'pos',
    appLabel: 'Billing & POS',
    icon: 'cart',
    accentColor: '#4F46E5',
    description: 'High-speed barcode checkout, cash drawer shifts, and tax invoices',
    features: ['Rapid barcode POS', 'Cash / UPI / Card / Khata', 'Daily register shifts', 'Sales returns']
  },
  {
    key: 'xyz-restaurant-owner',
    name: 'Chef Rahul Kapoor',
    email: 'rahul@xyzbistro.com',
    role: 'TENANT_OWNER',
    roleLabel: 'Executive Chef & Owner',
    tenantId: 'tenant-xyz-restaurant',
    tenantName: 'XYZ Gourmet Bistro',
    appId: 'restaurant',
    appLabel: 'Restaurant Ops',
    icon: 'utensils',
    accentColor: '#EA580C',
    description: 'Floor tables, handheld Captain Pad, Kitchen Display System, and 86 menu control',
    features: ['Floor sections & tables', 'Captain Order Pad (KOT)', 'Kitchen bump bar (KDS)', 'Manager PIN voids']
  },
  {
    key: 'city-retail-cashier',
    name: 'Dinesh Kumar',
    email: 'cashier@cityretailtools.com',
    role: 'STAFF',
    roleLabel: 'Store Cashier',
    tenantId: 'tenant-city-retail',
    tenantName: 'City Retail Hardware',
    appId: 'pos',
    appLabel: 'Billing & POS',
    icon: 'cart',
    accentColor: '#4F46E5',
    description: 'Checkout desk, register shifts, and customer receipts',
    features: ['Fast checkout', 'Shift closing']
  },
  {
    key: 'xyz-restaurant-captain',
    name: 'Captain Suresh',
    email: 'suresh.captain@xyzbistro.com',
    role: 'STAFF',
    roleLabel: 'Floor Captain',
    tenantId: 'tenant-xyz-restaurant',
    tenantName: 'XYZ Gourmet Bistro',
    appId: 'restaurant',
    appLabel: 'Restaurant Ops',
    icon: 'utensils',
    accentColor: '#EA580C',
    description: 'Table seating, taking guest orders, and firing KOTs',
    features: ['Quick seat', 'KOT dispatching']
  }
];

interface AuthContextType {
  user: AuthUser | null;
  isAuthenticated: boolean;
  login: (email: string, pass: string) => Promise<{ ok: boolean; suspended?: boolean; error?: string }>;
  loginAsPersona: (personaKey: string) => void;
  switchRoleInCurrentTenant: (role: Role) => void;
  logout: () => void;
  updateUserTenant: (tenantId: string, tenantName: string) => void;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  // Start with unauthenticated user so login screen and 1-tap sample store accounts are displayed
  const [user, setUser] = useState<AuthUser | null>(null);

  const login = async (email: string, pass: string): Promise<{ ok: boolean; suspended?: boolean; error?: string }> => {
    const emailNorm = email.trim().toLowerCase();

    try {
      const res = await apiClient.auth.login(emailNorm, pass || 'password123');
      if (res?.user) {
        setUser({
          id: res.user.id,
          name: res.user.name,
          email: res.user.email,
          role: res.user.role,
          tenantId: res.user.tenantId || 'tenant-abc-supermarket',
          tenantName: res.user.tenantName || 'InfinityHub Store'
        });
        return { ok: true };
      }
      return { ok: false, error: 'Authentication response missing user details' };
    } catch (err: any) {
      const msg = String(err?.message || '');
      if (/suspended|canceled|locked|423/i.test(msg)) {
        return { ok: false, suspended: true, error: msg };
      }

      const isNetworkError =
        err instanceof TypeError ||
        /network|failed to fetch|timeout|econnrefused|abort/i.test(msg);

      if (!isNetworkError) {
        return { ok: false, error: msg || 'Invalid store credentials' };
      }

      if (emailNorm === 'owner@suspendedmart.in') {
        return {
          ok: false,
          suspended: true,
          error: 'Workspace Metro Daily Mart is currently suspended. Contact platform support.'
        };
      }

      // Offline / server-unreachable fallback to seeded demo personas
      const persona = DEMO_PERSONAS.find(p => {
        const pEmail = p.email.toLowerCase();
        if (pEmail === emailNorm) return true;
        if (emailNorm === 'owner@abcsupermarket.com' && p.key === 'abc-supermarket-owner') return true;
        if (emailNorm === 'city@retail.com' && p.key === 'city-retail-owner') return true;
        if (emailNorm === 'contact@xyzbistro.com' && p.key === 'xyz-restaurant-owner') return true;
        return false;
      });

      if (persona) {
        setUser({
          id: persona.key,
          name: persona.name,
          email: persona.email,
          role: persona.role,
          tenantId: persona.tenantId,
          tenantName: persona.tenantName
        });
        return { ok: true };
      }

      if (emailNorm.includes('restaurant') || emailNorm.includes('bistro')) {
        setUser({
          id: 'usr-custom-restaurant',
          name: 'Restaurant Operator',
          email,
          role: 'TENANT_OWNER',
          tenantId: 'tenant-xyz-restaurant',
          tenantName: 'XYZ Gourmet Bistro'
        });
        return { ok: true };
      }

      if (emailNorm.includes('pos') || emailNorm.includes('retail')) {
        setUser({
          id: 'usr-custom-pos',
          name: 'POS Operator',
          email,
          role: 'TENANT_OWNER',
          tenantId: 'tenant-city-retail',
          tenantName: 'City Retail Hardware'
        });
        return { ok: true };
      }

      return { ok: false, error: 'Server unreachable and credentials do not match an offline demo account' };
    }
  };

  const loginAsPersona = (personaKey: string) => {
    const persona = DEMO_PERSONAS.find(p => p.key === personaKey) || DEMO_PERSONAS[0];
    apiClient.auth.login(persona.email, 'password123').catch(() => {});
    setUser({
      id: persona.key,
      name: persona.name,
      email: persona.email,
      role: persona.role,
      tenantId: persona.tenantId,
      tenantName: persona.tenantName
    });
  };

  const switchRoleInCurrentTenant = (role: Role) => {
    if (!user) return;
    const sameTenantPersona = DEMO_PERSONAS.find(
      p => p.tenantId === user.tenantId && p.role === role
    );
    if (sameTenantPersona) {
      apiClient.auth.login(sameTenantPersona.email, 'password123').catch(() => {});
      setUser({
        id: sameTenantPersona.key,
        name: sameTenantPersona.name,
        email: sameTenantPersona.email,
        role: sameTenantPersona.role,
        tenantId: sameTenantPersona.tenantId,
        tenantName: sameTenantPersona.tenantName
      });
      return;
    }
    setUser({ ...user, role });
  };

  const logout = () => {
    apiClient.auth.logout().catch(() => {});
    setUser(null);
  };

  const updateUserTenant = (tenantId: string, tenantName: string) => {
    if (user) {
      setUser({ ...user, tenantId, tenantName });
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: !!user,
        login,
        loginAsPersona,
        switchRoleInCurrentTenant,
        logout,
        updateUserTenant
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = (): AuthContextType => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
