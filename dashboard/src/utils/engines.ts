import type { CurrencySymbol, DatabaseState, DbRow, NumberFormatStyle, TableName } from '../types/zuppi';

export function formatMoney(
  amount: number,
  symbol: CurrencySymbol = '₹',
  style: NumberFormatStyle = 'INDIAN',
  decimals = 0
): string {
  const safe = Number.isFinite(amount) ? amount : 0;
  const locale = style === 'INDIAN' ? 'en-IN' : 'en-US';
  return `${symbol}${safe.toLocaleString(locale, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  })}`;
}

export function formatShortDate(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
}

export function formatRelative(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso).getTime();
  if (Number.isNaN(d)) return '—';
  const diffMin = Math.round((Date.now() - d) / 60000);
  if (diffMin < 0) {
    const ahead = -diffMin;
    if (ahead < 60) return `in ${ahead}m`;
    if (ahead < 1440) return `in ${Math.round(ahead / 60)}h`;
    return `in ${Math.round(ahead / 1440)}d`;
  }
  if (diffMin < 1) return 'just now';
  if (diffMin < 60) return `${diffMin}m ago`;
  if (diffMin < 1440) return `${Math.round(diffMin / 60)}h ago`;
  return `${Math.round(diffMin / 1440)}d ago`;
}

export function daysUntil(iso?: string | null): number {
  if (!iso) return 999;
  const now = new Date();
  now.setHours(0, 0, 0, 0);
  const due = new Date(iso);
  due.setHours(0, 0, 0, 0);
  return Math.round((due.getTime() - now.getTime()) / 86400_000);
}

export function downloadFile(filename: string, content: string, mime = 'application/json') {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export function rowsToCsv(rows: DbRow[]): string {
  if (!rows.length) return '';
  const keys = Array.from(new Set(rows.flatMap((r) => Object.keys(r))));
  const esc = (v: unknown) => {
    if (v === null || v === undefined) return '';
    const str = typeof v === 'object' ? JSON.stringify(v) : String(v);
    return /[",\n]/.test(str) ? `"${str.replace(/"/g, '""')}"` : str;
  };
  return [keys.join(','), ...rows.map((r) => keys.map((k) => esc(r[k])).join(','))].join('\n');
}

export function generateId(prefix = 'id'): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
}

export function generateInviteCode(): string {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = 'FAM-';
  for (let i = 0; i < 6; i++) {
    out += chars[Math.floor(Math.random() * chars.length)];
  }
  return out;
}

// ============================================================================
// UPI & Bank SMS Notification Parser Simulator (mirrors UpiNotificationParser)
// ============================================================================
export interface ParsedUpiResult {
  accepted: boolean;
  reason: string;
  amount: number | null;
  type: 'EXPENSE' | 'INCOME';
  merchant: string;
  category: string;
  upiId: string | null;
  utr: string | null;
  confidence: number;
}

const CATEGORY_RULES: { keywords: string[]; category: string }[] = [
  { keywords: ['swiggy', 'zomato', 'restaurant', 'cafe', 'coffee', 'biryani', 'tea', 'hotel', 'a2b', 'saravana', 'domino', 'kfc'], category: 'Food & Dining' },
  { keywords: ['blinkit', 'zepto', 'bigbasket', 'dmart', 'instamart', 'grocery', 'supermarket', 'milk', 'veg'], category: 'Groceries' },
  { keywords: ['uber', 'ola', 'rapido', 'shell', 'petrol', 'fuel', 'hpcl', 'metro', 'irctc', 'fastag'], category: 'Transportation' },
  { keywords: ['amazon', 'flipkart', 'myntra', 'ajio', 'meesho', 'croma', 'apple'], category: 'Shopping' },
  { keywords: ['jio', 'airtel', 'act', 'tneb', 'bescom', 'electricity', 'broadband', 'bill', 'recharge', 'gas', 'rent'], category: 'Bills & Utilities' },
  { keywords: ['netflix', 'spotify', 'hotstar', 'prime', 'icloud', 'youtube', 'chatgpt', 'subscription'], category: 'Subscriptions' },
  { keywords: ['pvr', 'inox', 'bookmyshow', 'movie', 'cinema', 'game'], category: 'Entertainment' },
  { keywords: ['apollo', 'pharmacy', 'hospital', 'clinic', 'medplus', 'cult', 'gym', 'doctor'], category: 'Health & Fitness' },
  { keywords: ['salary', 'payroll', 'stipend', 'bonus'], category: 'Salary' },
];

export function parseUpiNotification(
  rawText: string,
  messengerMode: 'OFF' | 'STRICT_BANK_ALERTS_ONLY' | 'ALL_FINANCIAL' = 'OFF',
  isMessengerApp = false
): ParsedUpiResult {
  const text = rawText.trim();
  const lower = text.toLowerCase();

  if (!text) {
    return { accepted: false, reason: 'Empty notification payload', amount: null, type: 'EXPENSE', merchant: '', category: 'Other', upiId: null, utr: null, confidence: 0 };
  }

  // Block OTP, login, promo, and non-transactional alerts
  if (/\b(otp|one time password|verification code|cvv|pin|login attempt|offer|cashback up to|flat \d+% off|pre-approved|apply now)\b/i.test(text)) {
    return { accepted: false, reason: 'Blocked: OTP / security / promotional alert ignored', amount: null, type: 'EXPENSE', merchant: '', category: 'Other', upiId: null, utr: null, confidence: 0.05 };
  }

  if (isMessengerApp && messengerMode === 'OFF') {
    return { accepted: false, reason: 'Blocked: WhatsApp / Messaging filter mode is OFF', amount: null, type: 'EXPENSE', merchant: '', category: 'Other', upiId: null, utr: null, confidence: 0 };
  }

  if (isMessengerApp && messengerMode === 'STRICT_BANK_ALERTS_ONLY') {
    if (!/(a\/c|acct|upi ref|utr|debited|credited|hdfc|sbi|icici|axis|kotak|paid via)/i.test(text)) {
      return { accepted: false, reason: 'Blocked: Personal/group chat message ignored by STRICT_BANK_ALERTS_ONLY', amount: null, type: 'EXPENSE', merchant: '', category: 'Other', upiId: null, utr: null, confidence: 0.1 };
    }
  }

  const amountMatch = text.match(/(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/i);
  const amount = amountMatch ? Number(amountMatch[1].replace(/,/g, '')) : null;

  if (!amount || Number.isNaN(amount) || amount <= 0) {
    return { accepted: false, reason: 'No valid INR/₹ amount detected', amount: null, type: 'EXPENSE', merchant: '', category: 'Other', upiId: null, utr: null, confidence: 0.15 };
  }

  const isCredit = /(credited|received|deposited|refund|salary|sent you)/i.test(lower) && !/(debited|paid|spent)/i.test(lower);
  const type: 'EXPENSE' | 'INCOME' = isCredit ? 'INCOME' : 'EXPENSE';

  const vpaMatch = text.match(/([a-zA-Z0-9._-]+@[a-zA-Z]{2,})/);
  const upiId = vpaMatch ? vpaMatch[1] : null;

  const utrMatch = text.match(/(?:upi\s*ref(?:\s*no\.?)?|utr|ref(?:\s*id|\s*no)?\.?)[:\s#-]*([0-9]{9,18})/i);
  const utr = utrMatch ? utrMatch[1] : null;

  // Clean bank-SMS merchant title
  let merchant = '';
  const toMatch = text.match(/(?:to|paid to|at|from)\s+(?:vpa\s+)?([A-Za-z0-9 &.'_-]{2,36}?)(?:\s+on|\s*\(|\.|,|;|\s+upi|\s+ref|$)/i);
  if (toMatch?.[1]) {
    merchant = toMatch[1].replace(/^vpa\s+/i, '').trim();
  }
  if (!merchant && upiId) {
    merchant = upiId.split('@')[0].replace(/[._-]+/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase());
  }
  if (!merchant) merchant = isCredit ? 'UPI Credit' : 'UPI Merchant';

  // Suggest category
  let category = type === 'INCOME' ? 'Freelance' : 'Other';
  const hay = `${merchant} ${upiId ?? ''} ${lower}`.toLowerCase();
  for (const rule of CATEGORY_RULES) {
    if (rule.keywords.some((kw) => hay.includes(kw))) {
      category = rule.category;
      break;
    }
  }

  const confidence = Math.min(0.99, 0.55 + (upiId ? 0.18 : 0) + (utr ? 0.18 : 0) + (merchant !== 'UPI Merchant' ? 0.08 : 0));
  return {
    accepted: true,
    reason: 'Accepted: valid financial transaction pattern detected',
    amount,
    type,
    merchant,
    category,
    upiId,
    utr,
    confidence,
  };
}

// ============================================================================
// Lightweight Sandbox SQL Runner (supports SELECT, COUNT, WHERE, ORDER, LIMIT)
// ============================================================================
export interface SqlRunResult {
  ok: boolean;
  columns: string[];
  rows: DbRow[];
  message: string;
  durationMs: number;
}

export function runSandboxSql(query: string, db: DatabaseState): SqlRunResult {
  const start = performance.now();
  const clean = query.trim().replace(/;+\s*$/, '');
  if (!clean) {
    return { ok: false, columns: [], rows: [], message: 'Enter a SQL query to run.', durationMs: 0 };
  }

  const selectMatch = clean.match(/^select\s+(.+?)\s+from\s+(?:public\.)?([a-z_]+)(.*)$/is);
  if (!selectMatch) {
    return {
      ok: false,
      columns: [],
      rows: [],
      message: 'Sandbox SQL supports SELECT queries on public.* tables (e.g. SELECT * FROM transactions WHERE amount > 500 LIMIT 10). Connect Live Supabase for full DDL/DML.',
      durationMs: Math.round(performance.now() - start),
    };
  }

  const [, colExpr, tableRaw, tail] = selectMatch;
  const tableName = tableRaw.toLowerCase() as TableName;
  if (!(tableName in db)) {
    return {
      ok: false,
      columns: [],
      rows: [],
      message: `Table "public.${tableName}" does not exist in Zuppi schema.`,
      durationMs: Math.round(performance.now() - start),
    };
  }

  let rows: DbRow[] = [...(db[tableName] as DbRow[])];

  // Basic WHERE clause: supports `col = 'val'`, `col != val`, `col > num`, `col < num`, AND conditions
  const whereMatch = tail.match(/\bwhere\s+(.+?)(?=\border\s+by|\blimit|$)/is);
  if (whereMatch) {
    const conds = whereMatch[1].split(/\s+and\s+/i);
    rows = rows.filter((r) => {
      return conds.every((cond) => {
        const m = cond.trim().match(/^([a-z_]+)\s*(=|!=|<>|>=|<=|>|<|ilike|like)\s*(.+)$/i);
        if (!m) return true;
        const [, k, op, rawVal] = m;
        const valStr = rawVal.trim().replace(/^'|'$/g, '');
        const cell = r[k];
        const cellStr = String(cell ?? '').toLowerCase();
        const opLow = op.toLowerCase();
        if (opLow === '=') {
          if (valStr.toLowerCase() === 'true') return cell === true;
          if (valStr.toLowerCase() === 'false') return cell === false;
          return cellStr === valStr.toLowerCase();
        }
        if (opLow === '!=' || opLow === '<>') return cellStr !== valStr.toLowerCase();
        if (opLow === 'like' || opLow === 'ilike') {
          const needle = valStr.replace(/%/g, '').toLowerCase();
          return cellStr.includes(needle);
        }
        const nCell = Number(cell);
        const nVal = Number(valStr);
        if (opLow === '>') return nCell > nVal;
        if (opLow === '<') return nCell < nVal;
        if (opLow === '>=') return nCell >= nVal;
        if (opLow === '<=') return nCell <= nVal;
        return true;
      });
    });
  }

  // ORDER BY
  const orderMatch = tail.match(/\border\s+by\s+([a-z_]+)(?:\s+(asc|desc))?/i);
  if (orderMatch) {
    const [, col, dir] = orderMatch;
    const mult = dir?.toLowerCase() === 'desc' ? -1 : 1;
    rows.sort((a, b) => {
      const av = a[col];
      const bv = b[col];
      if (typeof av === 'number' && typeof bv === 'number') return (av - bv) * mult;
      return String(av ?? '').localeCompare(String(bv ?? '')) * mult;
    });
  }

  // LIMIT
  const limitMatch = tail.match(/\blimit\s+(\d+)/i);
  if (limitMatch) {
    rows = rows.slice(0, Number(limitMatch[1]));
  }

  // COUNT(*)
  if (/^count\s*\(\s*\*?\s*\)$/i.test(colExpr.trim())) {
    return {
      ok: true,
      columns: ['count'],
      rows: [{ count: rows.length }],
      message: `1 row returned in sandbox`,
      durationMs: Math.round(performance.now() - start),
    };
  }

  // Column projection
  if (colExpr.trim() !== '*') {
    const requested = colExpr.split(',').map((c) => c.trim());
    rows = rows.map((r) => {
      const next: DbRow = {};
      requested.forEach((c) => {
        next[c] = r[c];
      });
      return next;
    });
    return {
      ok: true,
      columns: requested,
      rows,
      message: `${rows.length} row(s) returned from public.${tableName}`,
      durationMs: Math.round(performance.now() - start),
    };
  }

  const columns = rows.length ? Array.from(new Set(rows.flatMap((r) => Object.keys(r)))) : [];
  return {
    ok: true,
    columns,
    rows,
    message: `${rows.length} row(s) returned from public.${tableName}`,
    durationMs: Math.round(performance.now() - start),
  };
}
