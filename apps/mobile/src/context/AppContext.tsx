import React, { createContext, useContext, useState, useEffect, useMemo } from 'react';
import { Alert } from 'react-native';
import { useTenant } from './TenantContext';

export type AppId = 'inventory' | 'pos' | 'restaurant' | 'app_catalog' | 'platform_admin';

export interface SuiteApp {
  id: AppId;
  name: string;
  tagline: string;
  status: 'active' | 'ready' | 'preview' | 'locked';
  icon: 'package' | 'cart' | 'store' | 'shield' | 'utensils';
  description: string;
  isLicensed?: boolean;
}

export const SUITE_APPS: SuiteApp[] = [
  {
    id: 'inventory',
    name: 'Inventory Management',
    tagline: 'Stock control, barcodes & warehouses',
    status: 'active',
    icon: 'package',
    description: 'Track SKU catalog, low-stock reorders, batch expiration, and physical audit counts.',
    isLicensed: true
  },
  {
    id: 'pos',
    name: 'Billing & POS',
    tagline: 'Retail barcode checkout',
    status: 'ready',
    icon: 'cart',
    description: 'Fast register checkout, digital receipt generation, and payment handling.',
    isLicensed: true
  },
  {
    id: 'restaurant',
    name: 'Restaurant Ops',
    tagline: 'Table management, Captain Pad & KDS',
    status: 'ready',
    icon: 'utensils',
    description: 'Visual floor plan, handheld captain order pad, kitchen line display, and table settlement.',
    isLicensed: true
  },
  {
    id: 'app_catalog',
    name: 'App Marketplace',
    tagline: 'Explore business suites',
    status: 'preview',
    icon: 'store',
    description: 'Discover Restaurant Management, HR/Payroll, and Appointment booking modules.',
    isLicensed: false
  }
];

interface AppContextType {
  activeAppId: AppId;
  activeApp: SuiteApp;
  switchApp: (appId: AppId) => void;
  availableApps: SuiteApp[];
  isPosLicensed: boolean;
  isRestaurantLicensed: boolean;
}

const AppContext = createContext<AppContextType | undefined>(undefined);

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { tenant } = useTenant();
  const activeModules = tenant?.activeModules || [];
  const isPosLicensed =
    tenant?.applicationId === 'pos' ||
    tenant?.applicationId === 'restaurant' ||
    activeModules.includes('pos');
  const isRestaurantLicensed =
    tenant?.applicationId === 'restaurant' ||
    activeModules.includes('restaurant');

  const [activeAppId, setActiveAppId] = useState<AppId>(() => (
    tenant?.applicationId === 'restaurant' ? 'restaurant' : tenant?.applicationId === 'pos' ? 'pos' : 'inventory'
  ));

  useEffect(() => {
    if (tenant?.applicationId === 'restaurant') {
      setActiveAppId('restaurant');
    } else if (tenant?.applicationId === 'pos') {
      setActiveAppId('pos');
    } else if (tenant?.applicationId === 'inventory') {
      setActiveAppId('inventory');
    }
  }, [tenant?.applicationId, tenant?.id]);

  const switchApp = (appId: AppId) => {
    if (appId === 'pos' && !isPosLicensed) {
      Alert.alert(
        'License Required',
        `Your active workspace (${tenant?.name || 'Store'}) is not licensed for Billing & POS.`
      );
      return;
    }
    if (appId === 'restaurant' && !isRestaurantLicensed) {
      Alert.alert(
        'License Required',
        `Your active workspace (${tenant?.name || 'Store'}) is not licensed for Restaurant Ops.`
      );
      return;
    }
    setActiveAppId(appId);
  };

  const availableApps: SuiteApp[] = useMemo(() => {
    const list: SuiteApp[] = [
      {
        id: 'inventory',
        name: 'Inventory Management',
        tagline: isPosLicensed ? 'Included with Billing & POS' : 'Stock control, barcodes & ledger',
        status: activeAppId === 'inventory' ? 'active' : 'ready',
        icon: 'package',
        description: 'Track SKU catalog, low-stock alerts, barcode lookup, and stock ledger.',
        isLicensed: true
      }
    ];
    if (isPosLicensed) {
      list.push({
        id: 'pos',
        name: 'Billing & POS',
        tagline: 'Retail barcode checkout & shifts',
        status: activeAppId === 'pos' ? 'active' : 'ready',
        icon: 'cart',
        description: 'Fast register checkout, digital receipts, shift closing, and customer Khata.',
        isLicensed: true
      });
    }
    if (isRestaurantLicensed) {
      list.push({
        id: 'restaurant',
        name: 'Restaurant Ops (Demo Preview)',
        tagline: 'Table management, Captain Pad & KDS',
        status: activeAppId === 'restaurant' ? 'active' : 'ready',
        icon: 'utensils',
        description: 'Visual floor plan, handheld captain order pad, and kitchen line display.',
        isLicensed: true
      });
    }
    return list;
  }, [isPosLicensed, isRestaurantLicensed, activeAppId]);

  const activeApp = availableApps.find(a => a.id === activeAppId) || availableApps[0];

  return (
    <AppContext.Provider
      value={{
        activeAppId,
        activeApp,
        switchApp,
        availableApps,
        isPosLicensed,
        isRestaurantLicensed
      }}
    >
      {children}
    </AppContext.Provider>
  );
};

export const useApp = (): AppContextType => {
  const context = useContext(AppContext);
  if (!context) {
    throw new Error('useApp must be used within an AppProvider');
  }
  return context;
};

