import { Product, ProductVariant } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';

export const productService = {
  async getProducts(tenantId: string): Promise<Product[]> {
    return apiClient.inventory.getProducts(tenantId);
  },

  async getProductById(tenantId: string, productId: string): Promise<Product | null> {
    const prods = await apiClient.inventory.getProducts(tenantId);
    return prods.find((p: Product) => p.id === productId) || null;
  },

  async createProduct(
    tenantId: string,
    productData: Omit<Product, 'id' | 'tenantId' | 'createdAt' | 'updatedAt'>,
    _variants?: Omit<ProductVariant, 'id' | 'tenantId' | 'productId' | 'createdAt' | 'updatedAt'>[]
  ): Promise<Product> {
    return apiClient.inventory.createProduct(tenantId, productData);
  },

  async updateProduct(
    tenantId: string,
    productId: string,
    updates: Partial<Product>,
    _variants?: Omit<ProductVariant, 'id' | 'tenantId' | 'productId' | 'createdAt' | 'updatedAt'>[]
  ): Promise<Product> {
    return apiClient.inventory.updateProduct(tenantId, productId, updates);
  },

  async getProductVariants(_tenantId: string, _productId: string): Promise<ProductVariant[]> {
    return [];
  },

  async archiveProduct(tenantId: string, productId: string): Promise<Product> {
    return this.updateProduct(tenantId, productId, { status: 'archived' });
  },

  async deleteProduct(tenantId: string, productId: string): Promise<void> {
    await apiClient.inventory.deleteProduct(tenantId, productId);
  }
};
