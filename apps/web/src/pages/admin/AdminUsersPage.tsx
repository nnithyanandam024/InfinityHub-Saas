import React, { useState, useEffect } from 'react';
import { userService } from '../../services/userService';
import { User } from '@infinityhub/types';
import { LoadingSpinner } from '../../components/ui/EmptyState';
import { PageHeader } from '../../components/ui/PageHeader';
import { TableContainer } from '../../components/ui/DataTable';
import { Badge } from '../../components/ui/Badge';
import { ErrorBanner } from '../../components/ui/ErrorBanner';
import { Users } from 'lucide-react';

export const AdminUsersPage: React.FC = () => {
  const [users, setUsers] = useState<User[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const loadUsers = () => {
    setIsLoading(true);
    setLoadError(null);
    userService.getAllUsers()
      .then(u => setUsers(u))
      .catch((err: any) => setLoadError(err?.message || 'Unable to query global users directory'))
      .finally(() => setIsLoading(false));
  };

  useEffect(() => {
    loadUsers();
  }, []);

  if (isLoading) return <LoadingSpinner text="Querying global users directory..." />;

  if (loadError) {
    return (
      <ErrorBanner
        title="Failed to load global users"
        message={loadError}
        onRetry={loadUsers}
      />
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Global Tenant User Directory"
        subtitle="Directory of administrative, management, and staff credentials across workspaces."
        icon={Users}
      />

      <TableContainer>
          <table className="w-full text-xs text-left border-collapse">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-[11px] text-[#64748B] uppercase font-semibold tracking-wider">
                <th className="py-3 px-4">Name</th>
                <th className="py-3 px-4">Email</th>
                <th className="py-3 px-4">Assigned Tenant</th>
                <th className="py-3 px-4">Role</th>
                <th className="py-3 px-4 text-center">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0] text-[#475569]">
              {users.map(u => (
                <tr key={u.id} className="hover:bg-slate-50/80 transition-colors">
                  <td className="py-3 px-4 font-semibold text-[#0F172A]">{u.name}</td>
                  <td className="py-3 px-4 text-[#64748B]">{u.email}</td>
                  <td className="py-3 px-4 text-[#0F172A] font-medium">{u.tenantId || 'Global Platform Admin'}</td>
                  <td className="py-3 px-4 font-mono text-[11px]">
                    <Badge variant="primary" size="sm">{u.role}</Badge>
                  </td>
                  <td className="py-3 px-4 text-center">
                    <Badge variant="success" size="sm">ACTIVE</Badge>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
      </TableContainer>
    </div>
  );
};
