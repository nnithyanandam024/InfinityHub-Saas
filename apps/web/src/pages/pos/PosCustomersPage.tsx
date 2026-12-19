import React, { useState, useEffect } from 'react';
import { useTenant } from '../../context/TenantContext';
import { useToast } from '../../context/ToastContext';
import { posService } from '../../services/posService';
import {
  Users,
  Search,
  Plus,
  IndianRupee,
  Phone,
  MapPin,
  FileText,
  CreditCard,
  CheckCircle2
} from 'lucide-react';
import type { PosCustomer } from '@infinityhub/types';
import { PageHeader } from '../../components/ui/PageHeader';
import { Input } from '../../components/ui/Input';
import { Button } from '../../components/ui/Button';
import { Badge } from '../../components/ui/Badge';
import { Modal } from '../../components/ui/Modal';
import { ErrorBanner } from '../../components/ui/ErrorBanner';

export const PosCustomersPage: React.FC = () => {
  const { tenant } = useTenant();
  const { showToast } = useToast();
  const [customers, setCustomers] = useState<PosCustomer[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');

  // Add Customer Modal
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [formData, setFormData] = useState({
    name: '',
    phone: '',
    email: '',
    address: '',
    gstin: '',
    creditLimit: '15000'
  });

  // Settle Payment Modal
  const [activeCustomer, setActiveCustomer] = useState<PosCustomer | null>(null);
  const [isPaymentModalOpen, setIsPaymentModalOpen] = useState(false);
  const [paymentAmount, setPaymentAmount] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('cash');

  const loadCustomers = async () => {
    if (!tenant) return;
    setIsLoading(true);
    setLoadError(null);
    try {
      const list = await posService.getCustomers(tenant.id);
      setCustomers(list);
    } catch (err: any) {
      setLoadError(err?.message || 'Unable to load customer accounts');
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadCustomers();
  }, [tenant?.id]);

  const handleAddCustomer = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!tenant) return;
    try {
      await posService.createCustomer(tenant.id, {
        name: formData.name,
        phone: formData.phone,
        email: formData.email,
        address: formData.address,
        gstin: formData.gstin,
        creditLimit: Number(formData.creditLimit) || 10000
      });
      showToast(`Customer "${formData.name}" created`, 'success');
      setIsAddModalOpen(false);
      setFormData({ name: '', phone: '', email: '', address: '', gstin: '', creditLimit: '15000' });
      loadCustomers();
    } catch (err: any) {
      showToast(err?.message || 'Failed to create customer', 'error');
    }
  };

  const handleRecordPayment = async () => {
    if (!tenant || !activeCustomer) return;
    try {
      await posService.recordCustomerPayment(tenant.id, activeCustomer.id, {
        amount: Number(paymentAmount) || 0,
        paymentMethod,
        notes: `Direct Khata settlement from customer`
      });
      showToast(`Payment of ₹${paymentAmount} recorded`, 'success');
      setIsPaymentModalOpen(false);
      setActiveCustomer(null);
      setPaymentAmount('');
      loadCustomers();
    } catch (err: any) {
      showToast(err?.message || 'Failed to record payment', 'error');
    }
  };

  const filteredCustomers = customers.filter(c =>
    c.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
    c.phone.includes(searchQuery) ||
    (c.gstin && c.gstin.toLowerCase().includes(searchQuery.toLowerCase()))
  );

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customer Directory & Khata Ledger"
        subtitle="Store credit limits, customer debt tracking, and payment settlements"
        icon={Users}
        actions={
          <>
            <div className="w-full sm:w-60">
              <Input
                icon={Search}
                value={searchQuery}
                onChange={e => setSearchQuery(e.target.value)}
                placeholder="Search by name, phone..."
              />
            </div>
            <Button size="sm" icon={Plus} onClick={() => setIsAddModalOpen(true)}>
              Add Customer
            </Button>
          </>
        }
      />

      {loadError && (
        <ErrorBanner
          compact
          title="Failed to load customers"
          message={loadError}
          onRetry={loadCustomers}
        />
      )}

      {/* Customer Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {filteredCustomers.map(c => {
          const creditUsagePercent = Math.min(100, Math.round((c.currentBalance / (c.creditLimit || 1)) * 100));

          return (
            <div
              key={c.id}
              className="p-5 bg-white rounded-xl border border-[#E2E8F0] shadow-[0_1px_2px_rgba(15,23,42,0.04)] flex flex-col justify-between space-y-4"
            >
              <div>
                <div className="flex items-start justify-between">
                  <div>
                    <h3 className="text-sm font-bold text-[#0F172A]">{c.name}</h3>
                    <div className="flex items-center gap-1.5 text-xs text-[#64748B] mt-0.5">
                      <Phone className="w-3.5 h-3.5 text-slate-400" />
                      <span>{c.phone}</span>
                    </div>
                  </div>
                  {c.currentBalance > 0 ? (
                    <Badge variant="info" size="sm">Khata Due</Badge>
                  ) : (
                    <Badge variant="success" size="sm">Clear</Badge>
                  )}
                </div>

                {c.gstin && (
                  <div className="text-[11px] font-mono text-slate-500 mt-1">
                    GSTIN: {c.gstin}
                  </div>
                )}
                {c.address && (
                  <div className="text-[11px] text-slate-400 mt-1 flex items-start gap-1">
                    <MapPin className="w-3 h-3 shrink-0 mt-0.5 text-slate-400" />
                    <span className="line-clamp-1">{c.address}</span>
                  </div>
                )}
              </div>

              <div className="space-y-2 pt-3 border-t border-slate-100">
                <div className="flex items-baseline justify-between text-xs">
                  <span className="text-slate-500">Outstanding Balance:</span>
                  <span className="text-base font-black text-slate-900 font-display">
                    ₹{c.currentBalance.toLocaleString('en-IN')}
                  </span>
                </div>

                <div className="w-full bg-slate-100 h-1.5 rounded-full overflow-hidden">
                  <div
                    className={`h-full ${
                      creditUsagePercent > 80
                        ? 'bg-rose-500'
                        : creditUsagePercent > 50
                        ? 'bg-amber-500'
                        : 'bg-blue-600'
                    }`}
                    style={{ width: `${creditUsagePercent}%` }}
                  />
                </div>

                <div className="flex justify-between text-[10px] text-slate-400">
                  <span>Credit Limit: ₹{c.creditLimit.toLocaleString('en-IN')}</span>
                  <span>{creditUsagePercent}% utilized</span>
                </div>
              </div>

              <div className="pt-1 flex gap-2">
                <Button
                  size="sm"
                  variant={c.currentBalance > 0 ? 'secondary' : 'outline'}
                  className="w-full"
                  onClick={() => {
                    setActiveCustomer(c);
                    setPaymentAmount(String(c.currentBalance));
                    setIsPaymentModalOpen(true);
                  }}
                  disabled={c.currentBalance <= 0}
                >
                  Receive Khata Payment
                </Button>
              </div>
            </div>
          );
        })}
      </div>

      {/* Add Customer Modal */}
      <Modal
        isOpen={isAddModalOpen}
        onClose={() => setIsAddModalOpen(false)}
        title="Add New Customer / Store Account"
        maxWidth="md"
      >
        <form onSubmit={handleAddCustomer} className="space-y-3 text-xs">
          <Input
            label="Customer / Trade Name"
            required
            value={formData.name}
            onChange={e => setFormData({ ...formData, name: e.target.value })}
            placeholder="e.g. Suresh Enterprises"
          />

          <Input
            label="Mobile Number"
            required
            value={formData.phone}
            onChange={e => setFormData({ ...formData, phone: e.target.value })}
            placeholder="e.g. 98401 22334"
          />

          <Input
            label="GSTIN (Optional for B2B)"
            value={formData.gstin}
            onChange={e => setFormData({ ...formData, gstin: e.target.value })}
            placeholder="e.g. 33AAAAA0000A1Z5"
            className="font-mono"
          />

          <Input
            label="Store Credit Limit (₹)"
            type="number"
            value={formData.creditLimit}
            onChange={e => setFormData({ ...formData, creditLimit: e.target.value })}
          />

          <Input
            label="Address"
            value={formData.address}
            onChange={e => setFormData({ ...formData, address: e.target.value })}
            placeholder="Local shop/street address"
          />

          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" size="sm" variant="outline" onClick={() => setIsAddModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" size="sm" variant="primary">
              Save Customer
            </Button>
          </div>
        </form>
      </Modal>

      {/* Settle Khata Payment Modal */}
      <Modal
        isOpen={isPaymentModalOpen && !!activeCustomer}
        onClose={() => setIsPaymentModalOpen(false)}
        title="Receive Khata Debt Payment"
        description={activeCustomer ? `Customer: ${activeCustomer.name} (Current Balance: ₹${activeCustomer.currentBalance})` : undefined}
        maxWidth="sm"
      >
        <div className="space-y-4">
          <Input
            label="Amount Received (₹)"
            type="number"
            value={paymentAmount}
            onChange={e => setPaymentAmount(e.target.value)}
            className="text-base font-bold"
          />

          <div>
            <label className="block text-xs font-semibold text-[#0F172A] mb-1">
              Payment Tender
            </label>
            <select
              value={paymentMethod}
              onChange={e => setPaymentMethod(e.target.value)}
              className="w-full px-3 py-2 text-xs rounded-lg border border-[#E2E8F0] bg-white focus:outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="cash">Cash (Added to Register Drawer)</option>
              <option value="upi">UPI / Instant Bank Transfer</option>
              <option value="card">Card / Cheque</option>
            </select>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button size="sm" variant="outline" onClick={() => setIsPaymentModalOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" variant="primary" onClick={handleRecordPayment}>
              Confirm Payment
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
};
