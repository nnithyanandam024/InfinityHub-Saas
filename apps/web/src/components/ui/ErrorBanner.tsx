import React from 'react';
import { AlertCircle, RefreshCw } from 'lucide-react';
import { Button } from './Button';

export interface ErrorBannerProps {
  title?: string;
  message: string;
  onRetry?: () => void;
  retryLabel?: string;
  compact?: boolean;
  className?: string;
}

export const ErrorBanner: React.FC<ErrorBannerProps> = ({
  title = 'Failed to load data',
  message,
  onRetry,
  retryLabel = 'Retry',
  compact = false,
  className = ''
}) => {
  if (compact) {
    return (
      <div
        role="alert"
        className={`flex flex-col sm:flex-row sm:items-center justify-between gap-3 px-4 py-3 rounded-xl border border-rose-200 bg-rose-50/70 text-rose-800 ${className}`}
      >
        <div className="flex items-start sm:items-center gap-2.5 min-w-0">
          <AlertCircle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5 sm:mt-0" />
          <div className="text-xs min-w-0">
            <span className="font-semibold">{title}: </span>
            <span className="text-rose-700">{message}</span>
          </div>
        </div>
        {onRetry && (
          <Button
            size="sm"
            variant="outline"
            icon={RefreshCw}
            onClick={onRetry}
            className="border-rose-200 text-rose-700 hover:bg-rose-100/70 shrink-0"
          >
            {retryLabel}
          </Button>
        )}
      </div>
    );
  }

  return (
    <div
      role="alert"
      className={`bg-white border border-rose-200 rounded-xl p-6 text-center max-w-md mx-auto my-6 space-y-3 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${className}`}
    >
      <div className="w-10 h-10 rounded-full bg-rose-50 border border-rose-100 text-rose-600 flex items-center justify-center mx-auto">
        <AlertCircle className="w-5 h-5" />
      </div>
      <div className="space-y-1">
        <div className="text-sm font-bold text-[#0F172A]">{title}</div>
        <p className="text-xs text-[#64748B] leading-relaxed">{message}</p>
      </div>
      {onRetry && (
        <div className="pt-1">
          <Button size="sm" variant="primary" icon={RefreshCw} onClick={onRetry}>
            {retryLabel}
          </Button>
        </div>
      )}
    </div>
  );
};
