import { User, Role } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { mockStore } from '../data/mockStore';

export const userService = {
  async getTenantUsers(tenantId: string): Promise<User[]> {
    try {
      return await apiClient.team.list();
    } catch {
      return mockStore.getTenantUsers(tenantId);
    }
  },

  async getAllUsers(): Promise<User[]> {
    return mockStore.getAllUsers();
  },

  async inviteUser(tenantId: string, data: { name: string; email: string; role: Role; password?: string }): Promise<User> {
    try {
      return await apiClient.team.createMember({
        name: data.name,
        email: data.email,
        password: data.password || 'password123',
        role: data.role
      });
    } catch (err: any) {
      if (err?.message && !err.message.toLowerCase().includes('failed to fetch')) throw err;
      return mockStore.inviteTenantUser(tenantId, data);
    }
  },

  async updateUser(tenantId: string, userId: string, data: Partial<User>): Promise<User> {
    try {
      if (data.role || data.status) {
        return await apiClient.team.updateMember(userId, {
          role: data.role || 'STAFF',
          status: data.status || 'active'
        });
      }
    } catch (err: any) {
      if (err?.message && !err.message.toLowerCase().includes('failed to fetch')) throw err;
    }
    return mockStore.updateTenantUser(tenantId, userId, data);
  },

  async deleteUser(tenantId: string, userId: string, requesterUserId?: string): Promise<void> {
    return mockStore.deleteTenantUser(tenantId, userId, requesterUserId);
  }
};
