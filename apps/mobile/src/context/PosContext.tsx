import React, { createContext, useContext, useState, useEffect, useCallback, useMemo } from 'react';
import * as ReactNative from 'react-native';
import {
  Product,
  Category,
  PosOrderItem,
  PosOrder,
  Invoice,
  RegisterShift,
  PosCustomer,
  PosPaymentRecord,
  PosReturn
} from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { useTenant } from './TenantContext';
import { useAuth } from './AuthContext';
import { calculateItemGst, buildHsnSummary } from '../utils/mobileGstUtils';
import { numberToIndianWords } from '../utils/mobileNumberToWords';
import { generateUpiIntentUri } from '../utils/mobileUpiQr';
import { offlineQueueService } from '../database/offlineQueueService';

export interface PosTaxConfig {
  gstin: string;
  pan: string;
  state: string;
  stateCode: string;
  legalName: string;
  tradeName: string;
  address: string;
  phone: string;
  upiId: string;
  currency: string;
  currencySymbol: string;
}

export interface AppliedDiscount {
  type: 'percent' | 'flat';
  value: number;
}

interface PosContextType {
  cart: PosOrderItem[];
  addToCart: (product: Product, quantity?: number) => void;
  updateCartItemQuantity: (productId: string, quantity: number) => void;
  removeFromCart: (productId: string) => void;
  clearCart: () => void;
  appliedDiscount: AppliedDiscount | null;
  setAppliedDiscount: (discount: AppliedDiscount | null) => void;
  selectedCustomer: PosCustomer | null;
  setSelectedCustomer: (customer: PosCustomer | null) => void;
  currentShift: RegisterShift | null;
  invoices: Invoice[];
  customers: PosCustomer[];
  taxConfig: PosTaxConfig;
  isLoading: boolean;
  loadError: string | null;
  totals: {
    subtotal: number;
    discountAmount: number;
    taxableAmount: number;
    cgstAmount: number;
    sgstAmount: number;
    rawTotal: number;
    grandTotal: number;
    roundingAdjustment: number;
    totalItemCount: number;
  };
  openShift: (startingFloat: number, notes?: string) => Promise<RegisterShift>;
  recordDrawerMovement: (
    type: 'cash_in' | 'cash_out' | 'drawer_pop_no_sale',
    amount: number,
    reason: string
  ) => Promise<void>;
  closeShift: (actualCashCounted: number, notes?: string) => Promise<RegisterShift>;
  checkout: (paymentData: {
    payments: PosPaymentRecord[];
    tenderedAmount?: number;
    changeDue?: number;
    notes?: string;
  }) => Promise<{ order: PosOrder; invoice: Invoice }>;
  processReturn: (
    invoiceId: string,
    payload: {
      returnedItems: any[];
      refundMethod?: 'cash' | 'upi' | 'store_credit';
      cashierName?: string;
    }
  ) => Promise<{ creditNoteNumber: string; posReturn: PosReturn }>;
  recordCustomerPayment: (
    customerId: string,
    amount: number,
    paymentMethod?: string,
    reference?: string
  ) => Promise<void>;
  refreshPosData: () => Promise<void>;
  pendingSyncCount: number;
  syncPendingBills: () => Promise<{ synced: number; remaining: number }>;
}

const DEFAULT_TAX_CONFIG: PosTaxConfig = {
  gstin: '33AABCK1234F1Z5',
  pan: 'AABCK1234F',
  state: 'Tamil Nadu',
  stateCode: '33',
  legalName: 'Kumar Enterprises Retail Pvt Ltd',
  tradeName: 'Kumar Supermarket & Departmental Stores',
  address: '142, Cross Cut Road, Gandhipuram, Coimbatore - 641012',
  phone: '+91 98421 55678',
  upiId: 'kumarsupermarket@okaxis',
  currency: 'INR',
  currencySymbol: '₹'
};

const PosContext = createContext<PosContextType | undefined>(undefined);

export const PosProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { tenant } = useTenant();
  const { user } = useAuth();

  const [cart, setCart] = useState<PosOrderItem[]>([]);
  const [appliedDiscount, setAppliedDiscount] = useState<AppliedDiscount | null>(null);
  const [selectedCustomer, setSelectedCustomer] = useState<PosCustomer | null>(null);
  const [currentShift, setCurrentShift] = useState<RegisterShift | null>(null);
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [customers, setCustomers] = useState<PosCustomer[]>([]);
  const [taxConfig, setTaxConfig] = useState<PosTaxConfig>(DEFAULT_TAX_CONFIG);
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [pendingSyncCount, setPendingSyncCount] = useState<number>(0);

  const tenantId = tenant?.id || 'tenant-city-retail';

  const refreshPendingSyncCount = useCallback(async () => {
    try {
      const rows = await offlineQueueService.getPendingBills(tenantId);
      setPendingSyncCount(rows.length);
    } catch {
      // ignore
    }
  }, [tenantId]);

  const syncPendingBills = useCallback(async () => {
    const res = await offlineQueueService.flushPendingBills(tenantId);
    setPendingSyncCount(res.remaining);
    if (res.synced > 0) {
      loadPosData();
    }
    return res;
  }, [tenantId]);

  // Load Initial POS Data
  const loadPosData = useCallback(async () => {
    if (!tenantId) return;
    setIsLoading(true);
    setLoadError(null);
    try {
      const data = await apiClient.pos.getInitData(tenantId);
      if (data) {
        if (data.products && data.products.length > 0) {
          await offlineQueueService.cacheCatalog(tenantId, data.products);
        }
        setCurrentShift(data.currentShift || null);
        setInvoices(data.recentInvoices || []);
        setCustomers(data.customers || []);
        if (data.taxConfig) setTaxConfig(data.taxConfig);
      }
    } catch (err: any) {
      const msg = String(err?.message || '');
      const isNetworkError =
        err instanceof TypeError ||
        /network|failed to fetch|timeout|econnrefused|abort/i.test(msg);
      if (!isNetworkError) {
        setLoadError(msg || 'Failed to load POS workspace');
      }
      // Preserve in-memory/SQLite state instead of inventing mock shifts
      setCurrentShift(null);
    } finally {
      setIsLoading(false);
    }
  }, [tenantId]);

  useEffect(() => {
    loadPosData();
    refreshPendingSyncCount();
  }, [loadPosData, refreshPendingSyncCount]);

  // Automatic background reconnect flush for offline PENDING_SYNC bills
  useEffect(() => {
    if (pendingSyncCount <= 0) return;

    const tryFlushWhenOnline = async () => {
      try {
        const res = await fetch(`${apiClient.getBaseUrl()}/api/v1/health`);
        if (res.ok) {
          await syncPendingBills();
        }
      } catch {
        // Still offline; retry next interval or foreground event
      }
    };

    const intervalId = setInterval(tryFlushWhenOnline, 8000);
    const AppState = (ReactNative as any).AppState;
    const sub = AppState?.addEventListener?.('change', (nextState: string) => {
      if (nextState === 'active') {
        tryFlushWhenOnline();
      }
    });

    return () => {
      clearInterval(intervalId);
      sub?.remove?.();
    };
  }, [pendingSyncCount, syncPendingBills]);

  // Add Item to Cart
  const addToCart = useCallback((product: Product, quantity: number = 1) => {
    setCart(prev => {
      const existingIdx = prev.findIndex(item => item.productId === product.id);
      const taxRate = 18; // Default GST rate
      const unitPrice = product.sellingPrice || 100;

      if (existingIdx !== -1) {
        const item = prev[existingIdx];
        const newQty = item.quantity + quantity;
        const gst = calculateItemGst(unitPrice, newQty, taxRate, 0);

        const updated = [...prev];
        updated[existingIdx] = {
          ...item,
          quantity: newQty,
          taxableAmount: gst.taxableAmount,
          cgstAmount: gst.cgstAmount,
          sgstAmount: gst.sgstAmount,
          total: gst.lineTotal
        };
        return updated;
      }

      const gst = calculateItemGst(unitPrice, quantity, taxRate, 0);
      const newItem: PosOrderItem = {
        productId: product.id,
        productName: product.name,
        sku: product.sku,
        barcode: product.barcode,
        hsnCode: (product as any).hsnCode || '0902',
        unitPrice,
        mrp: product.costPrice ? product.costPrice * 1.3 : unitPrice,
        quantity,
        unit: product.unit || 'pcs',
        discountPercent: 0,
        discountAmount: 0,
        taxRate,
        cgstRate: gst.cgstRate,
        cgstAmount: gst.cgstAmount,
        sgstRate: gst.sgstRate,
        sgstAmount: gst.sgstAmount,
        igstRate: 0,
        igstAmount: 0,
        taxableAmount: gst.taxableAmount,
        total: gst.lineTotal
      };

      return [...prev, newItem];
    });
  }, []);

  // Update Cart Item Quantity
  const updateCartItemQuantity = useCallback((productId: string, quantity: number) => {
    setCart(prev => {
      if (quantity <= 0) {
        return prev.filter(item => item.productId !== productId);
      }
      return prev.map(item => {
        if (item.productId !== productId) return item;
        const gst = calculateItemGst(item.unitPrice, quantity, item.taxRate, item.discountAmount);
        return {
          ...item,
          quantity,
          taxableAmount: gst.taxableAmount,
          cgstAmount: gst.cgstAmount,
          sgstAmount: gst.sgstAmount,
          total: gst.lineTotal
        };
      });
    });
  }, []);

  // Remove From Cart
  const removeFromCart = useCallback((productId: string) => {
    setCart(prev => prev.filter(item => item.productId !== productId));
  }, []);

  // Clear Cart
  const clearCart = useCallback(() => {
    setCart([]);
    setAppliedDiscount(null);
    setSelectedCustomer(null);
  }, []);

  // Calculate Totals
  const totals = useMemo(() => {
    const rawSubtotal = cart.reduce((acc, item) => acc + item.unitPrice * item.quantity, 0);
    const totalItemCount = cart.reduce((acc, item) => acc + item.quantity, 0);

    let discountAmount = 0;
    if (appliedDiscount) {
      if (appliedDiscount.type === 'percent') {
        discountAmount = Math.round((rawSubtotal * (appliedDiscount.value / 100)) * 100) / 100;
      } else {
        discountAmount = Math.min(rawSubtotal, appliedDiscount.value);
      }
    }

    const netSubtotal = Math.max(0, rawSubtotal - discountAmount);
    // Back-calculate 18% standard tax
    const taxableAmount = Math.round((netSubtotal / 1.18) * 100) / 100;
    const totalTax = Math.round((netSubtotal - taxableAmount) * 100) / 100;
    const cgstAmount = Math.round((totalTax / 2) * 100) / 100;
    const sgstAmount = Math.round((totalTax - cgstAmount) * 100) / 100;

    const rawTotal = taxableAmount + cgstAmount + sgstAmount;
    const grandTotal = Math.round(rawTotal);
    const roundingAdjustment = Math.round((grandTotal - rawTotal) * 100) / 100;

    return {
      subtotal: rawSubtotal,
      discountAmount,
      taxableAmount,
      cgstAmount,
      sgstAmount,
      rawTotal,
      grandTotal,
      roundingAdjustment,
      totalItemCount
    };
  }, [cart, appliedDiscount]);

  // Open Shift
  const openShift = async (startingFloat: number, notes?: string): Promise<RegisterShift> => {
    const res = await apiClient.pos.openShift(tenantId, {
      registerId: 'REG-MOBILE-01',
      cashierId: user?.id || 'usr-mobile',
      cashierName: user?.name || 'Mobile Cashier',
      startingFloat,
      notes
    });
    setCurrentShift(res.shift);
    return res.shift;
  };

  // Cash Drawer Movement
  const recordDrawerMovement = async (
    type: 'cash_in' | 'cash_out' | 'drawer_pop_no_sale',
    amount: number,
    reason: string
  ): Promise<void> => {
    const res = await apiClient.pos.recordDrawerMovement(tenantId, {
      shiftId: currentShift?.id || '',
      cashierId: user?.id || 'usr-mobile',
      cashierName: user?.name || 'Mobile Cashier',
      type,
      amount,
      reason
    });
    if (res && res.shift) setCurrentShift(res.shift);
  };

  // Close Shift (Z-Report)
  const closeShift = async (actualCashCounted: number, notes?: string): Promise<RegisterShift> => {
    const res = await apiClient.pos.closeShift(tenantId, {
      shiftId: currentShift?.id || '',
      actualCashCounted,
      closedBy: user?.name || 'Mobile Cashier',
      notes
    });
    setCurrentShift(null);
    return res.shift;
  };

  // Complete Checkout (Idempotent clientUuid + SQLite Offline Queue + Java SHA-256 Receipt Signing)
  const checkout = async (paymentData: {
    payments: PosPaymentRecord[];
    tenderedAmount?: number;
    changeDue?: number;
    notes?: string;
  }): Promise<{ order: PosOrder; invoice: Invoice }> => {
    const clientUuid = `mob-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
    const payload = {
      clientUuid,
      cashierId: user?.id || 'usr-mobile',
      cashierName: user?.name || 'Mobile Cashier',
      customerId: selectedCustomer?.id,
      customerName: selectedCustomer?.name,
      customerPhone: selectedCustomer?.phone,
      customerGstin: selectedCustomer?.gstin,
      customerStateCode: selectedCustomer?.stateCode || '33',
      items: cart,
      payments: paymentData.payments,
      tenderedAmount: paymentData.tenderedAmount,
      changeDue: paymentData.changeDue,
      notes: paymentData.notes
    };

    try {
      const res = await apiClient.pos.checkout(tenantId, payload);
      setInvoices(prev => [res.invoice, ...prev]);
      clearCart();
      loadPosData();
      return res;
    } catch (err: any) {
      const msg = String(err?.message || '');
      const isNetworkError =
        err instanceof TypeError ||
        /network|failed to fetch|timeout|econnrefused|abort/i.test(msg);
      if (!isNetworkError) {
        throw err;
      }
      // Offline SQLite Queue + Cryptographic Receipt Signature via Native Java Bridge
      const { signatureHash } = await offlineQueueService.enqueueOfflineBill(
        tenantId,
        clientUuid,
        payload
      );
      await refreshPendingSyncCount();
      const invoiceNumber = `INV-${new Date().getFullYear()}-${Math.floor(1000 + Math.random() * 9000)}`;
      const orderId = `ord-${Date.now()}`;
      const now = new Date().toISOString();

      const hsnSummary = buildHsnSummary(cart);
      const grandTotalInWords = numberToIndianWords(totals.grandTotal);
      const upiQrString = generateUpiIntentUri(
        taxConfig.upiId,
        taxConfig.tradeName,
        totals.grandTotal,
        invoiceNumber
      );

      const newOrder: PosOrder = {
        id: orderId,
        orderNumber: `ORD-${Date.now()}`,
        invoiceNumber,
        tenantId,
        cashierId: user?.id || 'usr-mobile',
        cashierName: user?.name || 'Mobile Cashier',
        customerId: selectedCustomer?.id,
        customerName: selectedCustomer?.name,
        customerPhone: selectedCustomer?.phone,
        customerGstin: selectedCustomer?.gstin,
        items: cart,
        subtotal: totals.subtotal,
        totalDiscount: totals.discountAmount,
        taxableAmount: totals.taxableAmount,
        totalCgst: totals.cgstAmount,
        totalSgst: totals.sgstAmount,
        totalIgst: 0,
        totalTax: totals.cgstAmount + totals.sgstAmount,
        roundingAdjustment: totals.roundingAdjustment,
        grandTotal: totals.grandTotal,
        tenderedAmount: paymentData.tenderedAmount || totals.grandTotal,
        changeDue: paymentData.changeDue || 0,
        payments: paymentData.payments,
        paymentStatus: 'paid',
        orderStatus: 'completed',
        upiQrString,
        notes: paymentData.notes,
        createdAt: now,
        updatedAt: now
      };

      const newInvoice: Invoice = {
        id: `inv-${Date.now()}`,
        invoiceNumber,
        orderId,
        tenantId,
        tenantName: taxConfig.tradeName,
        tenantAddress: taxConfig.address,
        tenantGstin: taxConfig.gstin,
        tenantPan: taxConfig.pan,
        tenantState: taxConfig.state,
        tenantStateCode: taxConfig.stateCode,
        customerName: selectedCustomer?.name,
        customerPhone: selectedCustomer?.phone,
        customerGstin: selectedCustomer?.gstin,
        invoiceDate: now,
        isInterState: false,
        items: cart,
        hsnSummary,
        subtotal: totals.subtotal,
        totalDiscount: totals.discountAmount,
        taxableAmount: totals.taxableAmount,
        totalCgst: totals.cgstAmount,
        totalSgst: totals.sgstAmount,
        totalIgst: 0,
        totalTax: totals.cgstAmount + totals.sgstAmount,
        roundingAdjustment: totals.roundingAdjustment,
        grandTotal: totals.grandTotal,
        grandTotalInWords,
        payments: paymentData.payments,
        qrPayload: upiQrString,
        createdAt: now
      };

      // If charged to Khata, update customer balance locally
      if (selectedCustomer) {
        const khataPayment = paymentData.payments.find(p => p.method === 'credit_khata');
        if (khataPayment) {
          setCustomers(prev =>
            prev.map(c =>
              c.id === selectedCustomer.id
                ? { ...c, currentBalance: c.currentBalance + khataPayment.amount }
                : c
            )
          );
        }
      }

      setInvoices(prev => [newInvoice, ...prev]);
      clearCart();
      return { order: newOrder, invoice: newInvoice };
    }
  };

  // Sales Return
  const processReturn = async (
    invoiceId: string,
    payload: {
      returnedItems: any[];
      refundMethod?: 'cash' | 'upi' | 'store_credit';
      cashierName?: string;
    }
  ): Promise<{ creditNoteNumber: string; posReturn: PosReturn }> => {
    return apiClient.pos.processReturn(tenantId, invoiceId, payload);
  };

  // Record Customer Repayment
  const recordCustomerPayment = async (
    customerId: string,
    amount: number,
    paymentMethod: string = 'cash',
    reference?: string
  ): Promise<void> => {
    await apiClient.pos.recordCustomerPayment(tenantId, customerId, {
      amount,
      paymentMethod,
      reference
    });
    await loadPosData();
  };

  return (
    <PosContext.Provider
      value={{
        cart,
        addToCart,
        updateCartItemQuantity,
        removeFromCart,
        clearCart,
        appliedDiscount,
        setAppliedDiscount,
        selectedCustomer,
        setSelectedCustomer,
        currentShift,
        invoices,
        customers,
        taxConfig,
        isLoading,
        loadError,
        totals,
        openShift,
        recordDrawerMovement,
        closeShift,
        checkout,
        processReturn,
        recordCustomerPayment,
        refreshPosData: loadPosData,
        pendingSyncCount,
        syncPendingBills
      }}
    >
      {children}
    </PosContext.Provider>
  );
};

export const usePos = (): PosContextType => {
  const context = useContext(PosContext);
  if (!context) {
    throw new Error('usePos must be used within a PosProvider');
  }
  return context;
};
