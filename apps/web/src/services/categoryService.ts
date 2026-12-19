import { Category } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export const categoryService = {
  async getCategories(tenantId: string): Promise<Category[]> {
    return apiClient.inventory.getCategories(tenantId);
  },

  async createCategory(tenantId: string, data: Omit<Category, 'id' | 'tenantId' | 'createdAt' | 'updatedAt' | 'productCount'>): Promise<Category> {
    return apiClient.inventory.createCategory(tenantId, data);
  },

  async updateCategory(tenantId: string, categoryId: string, updates: Partial<Category>): Promise<Category> {
    return apiClient.inventory.updateCategory(tenantId, categoryId, updates);
  },

  async deleteCategory(tenantId: string, categoryId: string): Promise<void> {
    await apiClient.inventory.deleteCategory(tenantId, categoryId);
  }
};
