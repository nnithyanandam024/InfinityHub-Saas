export const theme = {
  colors: {
    primary: '#2563EB',
    primaryHover: '#1D4ED8',
    primaryTint: '#EFF6FF',
    primaryLight: '#DBEAFE',
    navy: '#0F172A',
    navyLight: '#1E293B',
    body: '#475569',
    muted: '#64748B',
    background: '#F8FAFC',
    card: '#FFFFFF',
    surfaceSubtle: '#F1F5F9',
    border: '#E2E8F0',
    borderFocus: '#93C5FD',
    success: '#16A34A',
    successBg: '#ECFDF5',
    successText: '#15803D',
    warning: '#F59E0B',
    warningBg: '#FFFBEB',
    warningText: '#B45309',
    danger: '#DC2626',
    dangerBg: '#FEF2F2',
    dangerText: '#B91C1C',
    info: '#0EA5E9',
    infoBg: '#F0F9FF',
    infoText: '#0369A1'
  },
  spacing: {
    xs: 4,
    sm: 8,
    md: 12,
    lg: 16,
    xl: 20,
    xxl: 24
  },
  radii: {
    xs: 4,
    sm: 6,
    md: 8,
    lg: 12,
    xl: 16,
    card: 12,
    sheet: 24,
    full: 9999
  },
  typography: {
    h1: { fontSize: 22, fontWeight: '700' as const, color: '#0F172A' },
    h2: { fontSize: 18, fontWeight: '700' as const, color: '#0F172A' },
    h3: { fontSize: 15, fontWeight: '600' as const, color: '#0F172A' },
    body: { fontSize: 14, fontWeight: '400' as const, color: '#475569' },
    bodyBold: { fontSize: 14, fontWeight: '600' as const, color: '#0F172A' },
    caption: { fontSize: 12, fontWeight: '500' as const, color: '#64748B' },
    badge: { fontSize: 11, fontWeight: '600' as const }
  },
  shadows: {
    card: {
      shadowColor: '#0F172A',
      shadowOffset: { width: 0, height: 2 },
      shadowOpacity: 0.05,
      shadowRadius: 6,
      elevation: 2
    },
    subtle: {
      shadowColor: '#0F172A',
      shadowOffset: { width: 0, height: 1 },
      shadowOpacity: 0.03,
      shadowRadius: 3,
      elevation: 1
    },
    hover: {
      shadowColor: '#0F172A',
      shadowOffset: { width: 0, height: 4 },
      shadowOpacity: 0.08,
      shadowRadius: 10,
      elevation: 4
    },
    sheet: {
      shadowColor: '#0F172A',
      shadowOffset: { width: 0, height: -4 },
      shadowOpacity: 0.12,
      shadowRadius: 16,
      elevation: 10
    }
  }
};

export type Theme = typeof theme;
