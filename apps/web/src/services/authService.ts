import { User, Role } from '@infinityhub/types';
import { apiClient } from '@infinityhub/api-client';
import { mockStore } from '../data/mockStore';

const AUTH_USER_KEY = 'infinityhub_auth_user_v2';
const ACTIVE_TENANT_KEY = 'infinityhub_active_tenant';
const ACCESS_TOKEN_KEY = 'infinityhub_access_token_v2';
const REFRESH_TOKEN_KEY = 'infinityhub_refresh_token_v2';

const safeStorage = {
  getItem: (key: string): string | null => {
    if (typeof localStorage !== 'undefined') {
      try { return localStorage.getItem(key); } catch { return null; }
    }
    return null;
  },
  setItem: (key: string, value: string): void => {
    if (typeof localStorage !== 'undefined') {
      try { localStorage.setItem(key, value); } catch { /* ignore */ }
    }
  },
  removeItem: (key: string): void => {
    if (typeof localStorage !== 'undefined') {
      try { localStorage.removeItem(key); } catch { /* ignore */ }
    }
  }
};

function isNetworkOfflineError(err: unknown): boolean {
  if (!(err instanceof Error)) return false;
  const msg = err.message.toLowerCase();
  return msg.includes('failed to fetch') || msg.includes('networkerror') || msg.includes('load failed');
}

// Keep localStorage synced whenever apiClient rotates refresh tokens
apiClient.onAuthTokenChange(({ accessToken, refreshToken }) => {
  if (accessToken) {
    safeStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
  } else {
    safeStorage.removeItem(ACCESS_TOKEN_KEY);
  }
  if (refreshToken) {
    safeStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
  } else {
    safeStorage.removeItem(REFRESH_TOKEN_KEY);
  }
});

// Rehydrate in-memory tokens on boot
const restoredAccess = safeStorage.getItem(ACCESS_TOKEN_KEY);
const restoredRefresh = safeStorage.getItem(REFRESH_TOKEN_KEY);
if (restoredAccess || restoredRefresh) {
  apiClient.setAuthTokens({ accessToken: restoredAccess, refreshToken: restoredRefresh });
}

export const authService = {
  async getCurrentUser(): Promise<User | null> {
    if (apiClient.getAccessToken()) {
      try {
        const me = await apiClient.auth.me();
        safeStorage.setItem(AUTH_USER_KEY, JSON.stringify(me));
        if (me.tenantId) {
          safeStorage.setItem(ACTIVE_TENANT_KEY, me.tenantId);
        } else {
          safeStorage.removeItem(ACTIVE_TENANT_KEY);
        }
        return me;
      } catch (err) {
        if (!isNetworkOfflineError(err)) {
          apiClient.clearAuthTokens();
          safeStorage.removeItem(AUTH_USER_KEY);
          return null;
        }
      }
    }

    const saved = safeStorage.getItem(AUTH_USER_KEY);
    if (saved && apiClient.getAccessToken()) {
      try {
        return JSON.parse(saved);
      } catch {
        return null;
      }
    }
    return null;
  },

  async login(email: string, password?: string, _role?: Role): Promise<User> {
    const emailNorm = email.trim().toLowerCase();
    const effectivePassword = password || 'password123';

    const res = await apiClient.auth.login(emailNorm, effectivePassword);
    const user = res.user as User;
    safeStorage.setItem(AUTH_USER_KEY, JSON.stringify(user));
    if (user.tenantId) {
      safeStorage.setItem(ACTIVE_TENANT_KEY, user.tenantId);
    } else {
      safeStorage.removeItem(ACTIVE_TENANT_KEY);
    }
    return user;
  },

  async resetPassword(email: string, newPassword: string): Promise<void> {
    mockStore.resetUserPasswordByEmail(email, newPassword);
  },

  async changePassword(_userId: string, currentPassword: string, newPassword: string): Promise<void> {
    await apiClient.auth.changePassword(currentPassword, newPassword);
  },

  async switchRole(role: Role, tenantId?: string): Promise<User> {
    const currentUserStr = safeStorage.getItem(AUTH_USER_KEY);
    let currentUser: User | null = null;
    try {
      if (currentUserStr) currentUser = JSON.parse(currentUserStr);
    } catch {
      // ignore
    }

    if (role === 'SUPER_ADMIN') {
      return this.login('admin@infinityhub.io', 'password123', 'SUPER_ADMIN');
    }

    const targetTenantId = currentUser?.tenantId || tenantId || safeStorage.getItem(ACTIVE_TENANT_KEY) || 'tenant-abc-supermarket';
    const users = mockStore.getTenantUsers(targetTenantId);
    const matched = users.find(u => u.role === role) || users[0];
    return this.login(matched.email, matched.password || 'password123', matched.role);
  },

  async logout(): Promise<void> {
    try {
      await apiClient.auth.logout();
    } catch {
      // Clear local session regardless of backend connectivity
    }
    safeStorage.removeItem(AUTH_USER_KEY);
    safeStorage.removeItem(ACTIVE_TENANT_KEY);
    safeStorage.removeItem(ACCESS_TOKEN_KEY);
    safeStorage.removeItem(REFRESH_TOKEN_KEY);
  }
};
