import React from 'react';
import { ShieldAlert, ArrowLeft, Lock, CheckCircle2, X } from 'lucide-react';
import { Button } from '../../components/ui/Button';
import { Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export const ScopeBoundaryPage: React.FC<{ type?: 'super_admin_blocked' | 'tenant_blocked' }> = ({
  type = 'super_admin_blocked'
}) => {
  const { role, user } = useAuth();
  const isTenantBlocked = type === 'tenant_blocked';
  const isUnauthenticated = isTenantBlocked && !user;
  const returnPath = isUnauthenticated ? '/login' : isTenantBlocked ? '/dashboard' : '/admin/dashboard';
  const returnLabel = isUnauthenticated
    ? 'Sign In'
    : isTenantBlocked
    ? 'Return to Store Workspace'
    : 'Return to Platform Admin Console';

  return (
    <div className="min-h-[80vh] flex items-center justify-center p-4">
      <div className="max-w-lg w-full bg-white rounded-[16px] border border-slate-200 shadow-xl overflow-hidden animate-in fade-in zoom-in-95">
        {/* Banner */}
        <div className="bg-rose-50 border-b border-rose-100 p-6 text-center">
          <div className="w-12 h-12 rounded-2xl bg-rose-100 border border-rose-200 text-rose-600 flex items-center justify-center mx-auto mb-3 shadow-sm">
            <ShieldAlert className="w-6 h-6" />
          </div>
          <span className="text-[11px] font-bold uppercase tracking-wider text-rose-700 bg-rose-200/60 px-2.5 py-0.5 rounded-full">
            {isUnauthenticated ? 'Authentication Required' : 'Security Policy Violation'}
          </span>
          <h2 className="text-xl font-black text-slate-900 mt-2">
            {isUnauthenticated
              ? 'Platform Session Required'
              : isTenantBlocked
              ? 'Tenant Access Boundary Enforced'
              : 'Zero-Trust Boundary Enforced'}
          </h2>
          <p className="text-xs text-rose-800/80 mt-1 max-w-sm mx-auto">
            {isUnauthenticated
              ? 'Please sign in with an authorized account to access this console.'
              : isTenantBlocked
              ? 'Tenant accounts are strictly isolated to their own store workspace and cannot access Platform Admin controls or other tenants.'
              : 'Super Administrators cannot inspect, modify, or interact with private customer business operational records.'}
          </p>
        </div>

        {/* Content */}
        <div className="p-6 space-y-4 text-xs">
          <div className="bg-amber-50/60 border border-amber-200/80 rounded-xl p-3 text-amber-900 space-y-1">
            <span className="font-bold flex items-center gap-1.5 text-amber-800">
              <Lock className="w-3.5 h-3.5" />
              Active Identity:{' '}
              <span className="font-mono text-blue-600">{isUnauthenticated ? 'GUEST' : role}</span>{' '}
              ({isTenantBlocked ? 'Tenant Scope' : 'Platform Scope'})
            </span>
            <p className="text-slate-500 leading-relaxed">
              {isTenantBlocked
                ? 'Customer users can only view and operate within their assigned store workspace.'
                : 'Platform administrators manage SaaS billing, subscriptions, and tenant provisioning, but do not have access to private customer business records.'}
            </p>
          </div>

          <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-xl space-y-1.5">
            <span className="font-bold text-slate-800 block text-[11px] uppercase tracking-wider">
              Enforced Access Restrictions:
            </span>
            <div className="grid grid-cols-2 gap-1.5 text-slate-600 text-[11px]">
              {isTenantBlocked ? (
                <>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Platform Admin Console
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Cross-Tenant Stores
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Global Plan Catalogs
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Tenant Suspension Controls
                  </div>
                </>
              ) : (
                <>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Customer Products
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Inventory Stock Records
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Purchase Invoices
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Supplier Contracts
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Financial Reports
                  </div>
                  <div className="flex items-center gap-1.5">
                    <X className="w-3.5 h-3.5 text-rose-500 flex-shrink-0" /> Store Private Settings
                  </div>
                </>
              )}
            </div>
          </div>

          <div className="pt-2 flex justify-center">
            <Link to={returnPath}>
              <Button size="sm" icon={ArrowLeft}>
                {returnLabel}
              </Button>
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
};
