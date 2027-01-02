import React, { useState } from 'react';
import type { CurrencySymbol, NumberFormatStyle } from '../types/zuppi';
import { formatMoney } from '../utils/engines';

export const Sparkline: React.FC<{ data: number[]; color?: string; width?: number; height?: number }> = ({
  data,
  color = 'var(--accent)',
  width = 88,
  height = 28,
}) => {
  if (!data.length) return null;
  const max = Math.max(...data, 1);
  const min = Math.min(...data, 0);
  const span = Math.max(max - min, 1);
  const pts = data.map((v, i) => {
    const x = (i / Math.max(data.length - 1, 1)) * width;
    const y = height - 4 - ((v - min) / span) * (height - 8);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  });
  return (
    <svg width={width} height={height} viewBox={`0 0 ${width} ${height}`} fill="none" aria-hidden="true">
      <polyline points={pts.join(' ')} stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
};

export interface TrendPoint {
  label: string;
  income: number;
  expense: number;
}

export const CashFlowTrendChart: React.FC<{
  points: TrendPoint[];
  currency: CurrencySymbol;
  formatStyle: NumberFormatStyle;
}> = ({ points, currency, formatStyle }) => {
  const [hoverIdx, setHoverIdx] = useState<number | null>(null);
  const w = 680;
  const h = 230;
  const padX = 20;
  const padY = 22;
  const plotW = w - padX * 2;
  const plotH = h - padY * 2;

  const maxVal = Math.max(...points.flatMap((p) => [p.income, p.expense]), 1000);
  const xAt = (i: number) => padX + (i / Math.max(points.length - 1, 1)) * plotW;
  const yAt = (v: number) => padY + plotH - (v / maxVal) * plotH;

  const buildPath = (vals: number[]) =>
    vals.map((v, i) => `${i === 0 ? 'M' : 'L'} ${xAt(i).toFixed(1)} ${yAt(v).toFixed(1)}`).join(' ');

  const buildArea = (vals: number[]) =>
    `${buildPath(vals)} L ${xAt(vals.length - 1).toFixed(1)} ${(padY + plotH).toFixed(1)} L ${xAt(0).toFixed(1)} ${(padY + plotH).toFixed(1)} Z`;

  const active = hoverIdx !== null ? points[hoverIdx] : null;

  return (
    <div style={{ position: 'relative', width: '100%' }}>
      <svg
        viewBox={`0 0 ${w} ${h}`}
        style={{ width: '100%', height: 'auto', display: 'block', overflow: 'visible' }}
        onMouseLeave={() => setHoverIdx(null)}
        aria-label="Cash flow trend chart"
      >
        <defs>
          <linearGradient id="incArea" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#10B981" stopOpacity="0.28" />
            <stop offset="100%" stopColor="#10B981" stopOpacity="0" />
          </linearGradient>
          <linearGradient id="expArea" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#F43F5E" stopOpacity="0.26" />
            <stop offset="100%" stopColor="#F43F5E" stopOpacity="0" />
          </linearGradient>
        </defs>

        {[0, 0.25, 0.5, 0.75, 1].map((t) => {
          const y = padY + plotH * t;
          return (
            <line key={t} x1={padX} x2={w - padX} y1={y} y2={y} stroke="var(--border-subtle)" strokeWidth="1" />
          );
        })}

        <path d={buildArea(points.map((p) => p.income))} fill="url(#incArea)" />
        <path d={buildArea(points.map((p) => p.expense))} fill="url(#expArea)" />
        <path d={buildPath(points.map((p) => p.income))} stroke="#10B981" strokeWidth="2.5" fill="none" strokeLinecap="round" strokeLinejoin="round" />
        <path d={buildPath(points.map((p) => p.expense))} stroke="#F43F5E" strokeWidth="2.5" fill="none" strokeLinecap="round" strokeLinejoin="round" />

        {points.map((p, i) => (
          <g key={p.label}>
            <rect
              x={xAt(i) - plotW / Math.max(points.length * 2, 2)}
              y={0}
              width={plotW / Math.max(points.length, 1)}
              height={h}
              fill="transparent"
              onMouseEnter={() => setHoverIdx(i)}
              style={{ cursor: 'crosshair' }}
            />
            {hoverIdx === i && (
              <>
                <line x1={xAt(i)} x2={xAt(i)} y1={padY} y2={padY + plotH} stroke="var(--border-strong)" strokeDasharray="3 3" />
                <circle cx={xAt(i)} cy={yAt(p.income)} r="5" fill="#10B981" stroke="var(--surface)" strokeWidth="2" />
                <circle cx={xAt(i)} cy={yAt(p.expense)} r="5" fill="#F43F5E" stroke="var(--surface)" strokeWidth="2" />
              </>
            )}
          </g>
        ))}

        {points.filter((_, i) => i % Math.ceil(points.length / 7) === 0 || i === points.length - 1).map((p) => {
          const i = points.indexOf(p);
          return (
            <text
              key={`lbl-${i}`}
              x={xAt(i)}
              y={h - 4}
              fill="var(--text-muted)"
              fontSize="10.5"
              textAnchor="middle"
              fontFamily="var(--font-mono)"
            >
              {p.label}
            </text>
          );
        })}
      </svg>

      {active && (
        <div
          className="surface-sub"
          style={{
            position: 'absolute',
            top: 8,
            right: 8,
            padding: '8px 12px',
            display: 'flex',
            gap: 14,
            fontSize: 12,
            pointerEvents: 'none',
            boxShadow: 'var(--shadow-md)',
          }}
        >
          <span className="fw-700 mono">{active.label}</span>
          <span className="text-income tabular fw-600">+{formatMoney(active.income, currency, formatStyle)}</span>
          <span className="text-expense tabular fw-600">-{formatMoney(active.expense, currency, formatStyle)}</span>
        </div>
      )}
    </div>
  );
};

export const RadialBudgetGauge: React.FC<{ percent: number; size?: number; label?: string }> = ({
  percent,
  size = 120,
  label = 'used',
}) => {
  const clamped = Math.max(0, Math.min(100, percent));
  const r = size * 0.4;
  const c = 2 * Math.PI * r;
  const offset = c - (clamped / 100) * c;
  const strokeColor = percent >= 100 ? 'var(--expense)' : percent >= 85 ? 'var(--warning)' : 'var(--accent)';

  return (
    <div style={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`}>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--surface-input)" strokeWidth="10" />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          stroke={strokeColor}
          strokeWidth="10"
          strokeLinecap="round"
          strokeDasharray={c}
          strokeDashoffset={offset}
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
          style={{ transition: 'stroke-dashoffset 400ms var(--ease)' }}
        />
      </svg>
      <div
        style={{
          position: 'absolute',
          inset: 0,
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <span className="tabular" style={{ fontSize: 22, fontWeight: 800, lineHeight: 1 }}>
          {Math.round(percent)}%
        </span>
        <span className="text-xs text-muted">{label}</span>
      </div>
    </div>
  );
};

export const SpendHeatmap28: React.FC<{
  days: { dateLabel: string; dayNum: number; amount: number }[];
  currency: CurrencySymbol;
  formatStyle: NumberFormatStyle;
}> = ({ days, currency, formatStyle }) => {
  const max = Math.max(...days.map((d) => d.amount), 1);
  return (
    <div className="heatmap-grid" aria-label="28-day spend intensity heatmap">
      {days.map((d) => {
        const ratio = d.amount / max;
        const lvl = d.amount <= 0 ? '' : ratio < 0.25 ? 'lvl-1' : ratio < 0.55 ? 'lvl-2' : ratio < 0.8 ? 'lvl-3' : 'lvl-4';
        return (
          <div
            key={d.dateLabel}
            className={`heatmap-cell ${lvl}`}
            title={`${d.dateLabel}: ${formatMoney(d.amount, currency, formatStyle)}`}
          >
            <span className="tabular fw-700">{d.dayNum}</span>
          </div>
        );
      })}
    </div>
  );
};
