import React, { useState, useEffect } from 'react';
import { useTenant } from '../../context/TenantContext';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { posService } from '../../services/posService';
import { ReceiptModal } from '../../components/pos/ReceiptModal';
import { ManagerPinModal } from '../../components/pos/ManagerPinModal';
import { PageHeader } from '../../components/ui/PageHeader';
import { Input } from '../../components/ui/Input';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { ErrorBanner } from '../../components/ui/ErrorBanner';
import { TableContainer } from '../../components/ui/DataTable';
import { Badge } from '../../components/ui/Badge';
import {
  Search,
  Receipt,
  Printer,
  RotateCcw,
  Ban,
  CheckCircle2,
  AlertTriangle,
  Calendar,
  IndianRupee
} from 'lucide-react';
import type { Invoice } from '@infinityhub/types';

export const PosInvoicesPage: React.FC = () => {
  const { tenant } = useTenant();
  const { role } = useAuth();
  const { showToast } = useToast();
  const canManageReturnsAndVoids = role === 'TENANT_OWNER' || role === 'MANAGER';

  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');

  // Modals
  const [selectedInvoice, setSelectedInvoice] = useState<Invoice | null>(null);
  const [isReceiptModalOpen, setIsReceiptModalOpen] = useState(false);

  // Return modal state
  const [returnInvoice, setReturnInvoice] = useState<Invoice | null>(null);
  const [isReturnModalOpen, setIsReturnModalOpen] = useState(false);
  const [returnReason, setReturnReason] = useState('Defective product');
  const [returnMethod, setReturnMethod] = useState<'cash' | 'upi' | 'store_credit'>('cash');

  // Void modal state
  const [voidInvoiceTarget, setVoidInvoiceTarget] = useState<Invoice | null>(null);
  const [isPinModalOpen, setIsPinModalOpen] = useState(false);

  const loadInvoices = async () => {
    if (!tenant) return;
    setIsLoading(true);
    setLoadError(null);
    try {
      const data = await posService.getInvoices(tenant.id, searchQuery);
      setInvoices(data);
    } catch (err: any) {
      setLoadError(err?.message || 'Unable to load sales invoices');
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadInvoices();

    const handleSync = (e: Event) => {
      const detail = (e as CustomEvent).detail;
      if (!detail || detail.type?.startsWith('pos:') || detail.type === 'stock:adjusted') {
        loadInvoices();
      }
    };
    window.addEventListener('infinityhub:sync', handleSync);
    return () => window.removeEventListener('infinityhub:sync', handleSync);
  }, [tenant?.id, searchQuery]);

  const handleOpenReceipt = (inv: Invoice) => {
    setSelectedInvoice(inv);
    setIsReceiptModalOpen(true);
  };

  const handleInitiateReturn = (inv: Invoice) => {
    setReturnInvoice(inv);
    setIsReturnModalOpen(true);
  };

  const handleConfirmReturn = async () => {
    if (!tenant || !returnInvoice) return;
    try {
      const returnedItems = returnInvoice.items.map(item => ({
        productId: item.productId,
        productName: item.productName,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        taxRate: item.taxRate,
        refundAmount: item.total,
        reason: returnReason
      }));

      const res = await posService.processReturn(tenant.id, returnInvoice.id, {
        returnedItems,
        refundMethod: returnMethod,
        managerApprovedBy: 'Store Supervisor'
      });

      showToast(`Sales Return Processed! Credit Note Generated: ${res.creditNoteNumber}`, 'success');
      setIsReturnModalOpen(false);
      setReturnInvoice(null);
      loadInvoices();
    } catch (err: any) {
      showToast(err?.message || 'Failed to process return', 'error');
    }
  };

  const handleInitiateVoid = (inv: Invoice) => {
    setVoidInvoiceTarget(inv);
    setIsPinModalOpen(true);
  };

  const handleConfirmVoid = async (pinData: { pin: string; managerName: string; reason: string }) => {
    if (!tenant || !voidInvoiceTarget) return;
    try {
      await posService.voidInvoice(tenant.id, voidInvoiceTarget.id, {
        managerPin: pinData.pin,
        managerApprovedBy: pinData.managerName,
        reason: pinData.reason
      });
      showToast(`Invoice ${voidInvoiceTarget.invoiceNumber} voided and stock reversed`, 'success');
      setVoidInvoiceTarget(null);
      loadInvoices();
    } catch (err: any) {
      showToast(err?.message || 'Void authorization failed', 'error');
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Sales Invoices & Tax Receipts"
        subtitle="Rule 46 CGST compliant consecutive sales register, thermal reprints & return credit notes"
        icon={Receipt}
        actions={
          <div className="w-full sm:w-64">
            <Input
              icon={Search}
              value={searchQuery}
              onChange={e => setSearchQuery(e.target.value)}
              placeholder="Search Invoice, Customer..."
            />
          </div>
        }
      />

      {/* Invoice Table */}
      {loadError && (
        <ErrorBanner
          compact
          title="Failed to load invoices"
          message={loadError}
          onRetry={loadInvoices}
        />
      )}
      <TableContainer>
          <table className="w-full text-left text-xs border-collapse">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-[11px] text-[#64748B] font-semibold uppercase tracking-wider">
                <th className="px-4 py-3">Invoice No</th>
                <th className="px-4 py-3">Date & Time</th>
                <th className="px-4 py-3">Customer</th>
                <th className="px-4 py-3">Taxable (₹)</th>
                <th className="px-4 py-3">GST (₹)</th>
                <th className="px-4 py-3">Grand Total (₹)</th>
                <th className="px-4 py-3">Tender Mode</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {isLoading ? (
                <tr>
                  <td colSpan={8} className="px-5 py-12 text-center text-slate-400">
                    Loading invoices...
                  </td>
                </tr>
              ) : invoices.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-5 py-12 text-center text-slate-400">
                    <Receipt className="w-8 h-8 mx-auto mb-2 text-slate-300" />
                    No sales invoices found for this workspace. Complete a checkout in the POS Terminal.
                  </td>
                </tr>
              ) : (
                invoices.map(inv => (
                  <tr key={inv.id} className="hover:bg-slate-50/70 transition-colors">
                    <td className="px-5 py-4 font-mono font-bold text-slate-900">
                      {inv.invoiceNumber}
                    </td>
                    <td className="px-5 py-4 text-slate-600">
                      {new Date(inv.invoiceDate).toLocaleString('en-IN', {
                        day: '2-digit',
                        month: 'short',
                        year: 'numeric',
                        hour: '2-digit',
                        minute: '2-digit'
                      })}
                    </td>
                    <td className="px-5 py-4">
                      <div className="font-semibold text-slate-900">
                        {inv.customerName || 'Walk-in Retail Customer'}
                      </div>
                      {inv.customerPhone && (
                        <div className="text-[11px] text-slate-400">{inv.customerPhone}</div>
                      )}
                    </td>
                    <td className="px-5 py-4 font-mono text-slate-600">
                      ₹{inv.taxableAmount.toFixed(2)}
                    </td>
                    <td className="px-5 py-4 font-mono text-slate-600">
                      ₹{inv.totalTax.toFixed(2)}
                    </td>
                    <td className="px-5 py-4 font-bold text-slate-900 font-display">
                      ₹{inv.grandTotal.toLocaleString('en-IN')}
                    </td>
                    <td className="px-5 py-4">
                      <div className="flex gap-1">
                        {inv.payments.map((p, i) => (
                          <Badge key={i} variant="neutral" size="sm" className="uppercase">
                            {p.method}
                          </Badge>
                        ))}
                      </div>
                    </td>
                    <td className="px-5 py-4 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          onClick={() => handleOpenReceipt(inv)}
                          title="Reprint Thermal Receipt"
                          className="p-1.5 rounded-lg text-slate-600 hover:text-blue-600 hover:bg-blue-50 transition-colors cursor-pointer"
                        >
                          <Printer className="w-4 h-4" />
                        </button>
                        {canManageReturnsAndVoids && (
                          <>
                            <button
                              onClick={() => handleInitiateReturn(inv)}
                              title="Verified Return & Credit Note"
                              className="p-1.5 rounded-lg text-slate-600 hover:text-amber-600 hover:bg-amber-50 transition-colors cursor-pointer"
                            >
                              <RotateCcw className="w-4 h-4" />
                            </button>
                            <button
                              onClick={() => handleInitiateVoid(inv)}
                              title="Manager Void (PIN Protected)"
                              className="p-1.5 rounded-lg text-slate-600 hover:text-rose-600 hover:bg-rose-50 transition-colors cursor-pointer"
                            >
                              <Ban className="w-4 h-4" />
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
      </TableContainer>

      {/* MODALS */}
      <ReceiptModal
        isOpen={isReceiptModalOpen}
        invoice={selectedInvoice}
        onClose={() => {
          setIsReceiptModalOpen(false);
          setSelectedInvoice(null);
        }}
      />

      <ManagerPinModal
        isOpen={isPinModalOpen}
        actionDescription={`Void Invoice: ${voidInvoiceTarget?.invoiceNumber} (₹${voidInvoiceTarget?.grandTotal})`}
        onClose={() => {
          setIsPinModalOpen(false);
          setVoidInvoiceTarget(null);
        }}
        onAuthorize={handleConfirmVoid}
      />

      {/* Return Modal */}
      <Modal
        isOpen={isReturnModalOpen && !!returnInvoice}
        onClose={() => setIsReturnModalOpen(false)}
        title="Process Sales Return & Issue Credit Note"
        description={returnInvoice ? `Original Invoice: ${returnInvoice.invoiceNumber} (₹${returnInvoice.grandTotal})` : undefined}
        maxWidth="md"
      >
        <div className="space-y-4">
          <div>
            <label className="block text-xs font-semibold text-[#0F172A] mb-1">
              Return Reason
            </label>
            <select
              value={returnReason}
              onChange={e => setReturnReason(e.target.value)}
              className="w-full px-3 py-2 text-xs rounded-lg border border-[#E2E8F0] bg-white focus:outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="Defective product">Defective / Damaged Item</option>
              <option value="Customer Exchange">Customer Size / Spec Exchange</option>
              <option value="Dissatisfied with performance">Dissatisfied with performance</option>
              <option value="Incorrect billing">Incorrect billing</option>
            </select>
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#0F172A] mb-1">
              Refund Tender Payout
            </label>
            <select
              value={returnMethod}
              onChange={e => setReturnMethod(e.target.value as any)}
              className="w-full px-3 py-2 text-xs rounded-lg border border-[#E2E8F0] bg-white focus:outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="cash">Cash (Deducted from Register Drawer)</option>
              <option value="upi">UPI / Instant Bank Transfer</option>
              <option value="store_credit">Store Credit Note / Khata Credit</option>
            </select>
          </div>

          <div className="p-3 bg-amber-50 border border-amber-200 rounded-lg text-xs text-amber-900">
            This action will automatically restock the returned items in inventory and issue an official GST Credit Note.
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button size="sm" variant="outline" onClick={() => setIsReturnModalOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" variant="primary" onClick={handleConfirmReturn}>
              Issue Credit Note
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
};
