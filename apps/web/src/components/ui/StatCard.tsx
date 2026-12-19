import React from 'react';
import { LucideIcon, ArrowUpRight, ArrowDownRight } from 'lucide-react';
import { Card } from './Card';

export interface StatCardProps {
  title: string;
  value: string | number;
  subtext?: string;
  icon: LucideIcon;
  iconColor?: string;
  iconBg?: string;
  trend?: {
    value: string;
    isPositive: boolean;
  };
  onClick?: () => void;
}

export const StatCard: React.FC<StatCardProps> = ({
  title,
  value,
  subtext,
  icon: Icon,
  iconColor = 'text-blue-600',
  iconBg = 'bg-blue-50',
  trend,
  onClick
}) => {
  return (
    <Card
      className={`p-5 h-full flex flex-col justify-between transition-all duration-150 ${
        onClick ? 'cursor-pointer hover:shadow-md hover:border-slate-300' : ''
      }`}
      onClick={onClick}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="flex flex-col gap-1 min-w-0">
          <span className="text-[11px] font-semibold text-[#64748B] uppercase tracking-wider truncate">{title}</span>
          <span className="text-2xl font-bold text-[#0F172A] tracking-tight truncate">{value}</span>
        </div>
        <div className={`p-2.5 rounded-lg ${iconBg} ${iconColor} shrink-0 flex items-center justify-center`}>
          <Icon className="w-5 h-5" />
        </div>
      </div>

      {(subtext || trend) && (
        <div className="mt-3 pt-3 border-t border-[#F1F5F9] flex items-center justify-between gap-2 text-xs text-[#64748B]">
          <span className="truncate">{subtext}</span>
          {trend && (
            <span
              className={`inline-flex items-center font-semibold gap-0.5 ${
                trend.isPositive ? 'text-emerald-600' : 'text-rose-600'
              }`}
            >
              {trend.isPositive ? <ArrowUpRight className="w-3.5 h-3.5" /> : <ArrowDownRight className="w-3.5 h-3.5" />}
              {trend.value}
            </span>
          )}
        </div>
      )}
    </Card>
  );
};
