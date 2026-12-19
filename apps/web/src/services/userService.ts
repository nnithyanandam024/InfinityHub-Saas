import { User, Role } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export const userService = {
  async getTenantUsers(_tenantId: string): Promise<User[]> {
    return apiClient.team.list();
  },

  async getAllUsers(): Promise<User[]> {
    return [];
  },

  async inviteUser(_tenantId: string, data: { name: string; email: string; role: Role; password?: string }): Promise<User> {
    return apiClient.team.createMember({
      name: data.name,
      email: data.email,
      password: data.password || 'password123',
      role: data.role
    });
  },

  async updateUser(_tenantId: string, userId: string, data: Partial<User>): Promise<User> {
    return apiClient.team.updateMember(userId, {
      role: data.role || 'STAFF',
      status: data.status || 'active'
    });
  },

  async deleteUser(_tenantId: string, userId: string, _requesterUserId?: string): Promise<void> {
    await apiClient.team.updateMember(userId, {
      role: 'STAFF',
      status: 'inactive'
    });
  }
};
