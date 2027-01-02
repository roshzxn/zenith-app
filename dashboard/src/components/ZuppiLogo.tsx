import React, { useEffect, useState } from 'react';
import QRCode from 'qrcode';

export const ZuppiLogo: React.FC<{ size?: number; rounded?: number }> = ({ size = 36, rounded = 11 }) => (
  <svg
    width={size}
    height={size}
    viewBox="0 0 108 108"
    fill="none"
    style={{ borderRadius: rounded, flexShrink: 0, display: 'block' }}
    aria-label="Zuppi emblem"
  >
    <defs>
      <radialGradient id="zuppiBg" cx="50%" cy="44%" r="58%">
        <stop offset="0%" stopColor="#1E3A09" />
        <stop offset="58%" stopColor="#0E180A" />
        <stop offset="100%" stopColor="#0A0A0A" />
      </radialGradient>
      <radialGradient id="zuppiBody" cx="43%" cy="28%" r="72%">
        <stop offset="0%" stopColor="#E2FF85" />
        <stop offset="42%" stopColor="#B6FF3B" />
        <stop offset="78%" stopColor="#5BE26B" />
        <stop offset="100%" stopColor="#247521" />
      </radialGradient>
      <linearGradient id="zuppiLeaf1" x1="54" y1="25" x2="66" y2="33" gradientUnits="userSpaceOnUse">
        <stop offset="0%" stopColor="#DDFF7A" />
        <stop offset="55%" stopColor="#B6FF3B" />
        <stop offset="100%" stopColor="#5BE26B" />
      </linearGradient>
    </defs>
    <rect width="108" height="108" fill="url(#zuppiBg)" />
    <g transform="translate(-9.72 -7.8) scale(1.18)">
      <path d="M54 37.5 L54.5 32" stroke="#2E8E22" strokeWidth="2.4" strokeLinecap="round" />
      <path d="M54.3 32.5 C54.8 24.8 64.5 23.2 66.2 26.0 C65.4 32.2 58.6 34.2 54.3 32.5 Z" fill="url(#zuppiLeaf1)" />
      <path d="M53.7 33.2 C51.2 27.8 44.5 28.0 44.6 31.2 C46.4 34.0 51.0 34.4 53.7 33.2 Z" fill="#B6FF3B" />
      <path d="M54 36 C67.8 36 78.2 44.2 78.4 57.5 C78.6 70.2 70.6 77.6 54 77.6 C37.4 77.6 29.4 70.2 29.6 57.5 C29.8 44.2 40.2 36 54 36 Z" fill="url(#zuppiBody)" />
      <rect x="34" y="44.2" width="40" height="18.6" rx="9" fill="#0A0A0A" />
      <path d="M41.5 55 Q45.5 49.8 49.5 55" stroke="#FFFFFF" strokeWidth="3" strokeLinecap="round" />
      <path d="M58.5 55 Q62.5 49.8 66.5 55" stroke="#FFFFFF" strokeWidth="3" strokeLinecap="round" />
      <circle cx="54" cy="71.4" r="9.6" fill="#0A0D0A" stroke="#B6FF3B" strokeWidth="1.9" />
      <path d="M49.8 67.2 L58.2 67.2 L49.8 75.6 L58.2 75.6" stroke="#B6FF3B" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
      <circle cx="42.2" cy="72.8" r="5.2" fill="#B6FF3B" opacity="0.9" />
      <circle cx="65.8" cy="72.8" r="5.2" fill="#B6FF3B" opacity="0.9" />
    </g>
  </svg>
);

export const QrCodePreview: React.FC<{ value: string; size?: number }> = ({ value, size = 160 }) => {
  const [svgMarkup, setSvgMarkup] = useState<string>('');

  useEffect(() => {
    let active = true;
    QRCode.toString(value || 'zuppi://tab/0', {
      type: 'svg',
      margin: 1,
      color: { dark: '#0A0D0A', light: '#FFFFFF' },
    })
      .then((svg) => {
        if (active) setSvgMarkup(svg);
      })
      .catch(() => {
        if (active) setSvgMarkup('');
      });
    return () => {
      active = false;
    };
  }, [value]);

  return (
    <div
      style={{
        width: size,
        height: size,
        borderRadius: 14,
        background: '#FFFFFF',
        padding: 8,
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        border: '1px solid var(--border)',
        flexShrink: 0,
      }}
      dangerouslySetInnerHTML={{ __html: svgMarkup }}
      aria-label={`QR code for ${value}`}
    />
  );
};
