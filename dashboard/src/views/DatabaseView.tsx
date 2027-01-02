import React, { useMemo, useState } from 'react';
import {
  CheckSquare,
  Code2,
  Copy,
  Database,
  Download,
  Edit3,
  Play,
  Plus,
  RotateCcw,
  Search,
  Shield,
  Trash2,
  Upload,
} from 'lucide-react';
import { useDashboard } from '../store/useDashboardStore';
import { MIGRATION_005_SQL, RPC_CATALOG, SCHEMA_MIGRATIONS, TABLE_CATALOG } from '../data/catalogs';
import type { DbRow, TableName } from '../types/zuppi';
import { downloadFile, rowsToCsv, runSandboxSql } from '../utils/engines';
import { Modal } from '../components/Modal';

type DbSubTab = 'browser' | 'sql' | 'schema' | 'migrations';

export const DatabaseView: React.FC = () => {
  const {
    db,
    conn,
    tableAccess,
    insertRow,
    updateRow,
    deleteRow,
    restoreRow,
    bulkDeleteRows,
    invokeRpc,
    importSnapshot,
    pushToast,
  } = useDashboard();

  const [subTab, setSubTab] = useState<DbSubTab>('browser');
  const [selectedTable, setSelectedTable] = useState<TableName>('transactions');
  const [search, setSearch] = useState('');
  const [showDeleted, setShowDeleted] = useState(true);
  const [sortCol, setSortCol] = useState<string>('');
  const [sortAsc, setSortAsc] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);

  // Row editor modal state
  const [editingRow, setEditingRow] = useState<{ mode: 'create' | 'edit'; pkValue?: string; draftJson: string } | null>(null);

  // SQL Console state
  const [sqlText, setSqlText] = useState('SELECT title, category, amount, payment_method, transaction_date FROM transactions WHERE amount > 500 ORDER BY amount DESC LIMIT 10;');
  const [sqlResult, setSqlResult] = useState<ReturnType<typeof runSandboxSql> | null>(null);
  const [rpcArgs, setRpcArgs] = useState<Record<string, Record<string, string>>>({});
  const [rpcOutput, setRpcOutput] = useState<{ name: string; ok: boolean; durationMs: number; payload: string } | null>(null);

  const meta = useMemo(() => TABLE_CATALOG.find((t) => t.name === selectedTable)!, [selectedTable]);
  const rawRows = (db[selectedTable] ?? []) as DbRow[];

  const filteredRows = useMemo(() => {
    let list = [...rawRows];
    if (!showDeleted && meta.softDelete) {
      list = list.filter((r) => r.is_deleted !== true);
    }
    const q = search.trim().toLowerCase();
    if (q) {
      list = list.filter((r) => JSON.stringify(r).toLowerCase().includes(q));
    }
    if (sortCol) {
      list.sort((a, b) => {
        const av = a[sortCol];
        const bv = b[sortCol];
        const cmp =
          typeof av === 'number' && typeof bv === 'number'
            ? av - bv
            : String(av ?? '').localeCompare(String(bv ?? ''));
        return sortAsc ? cmp : -cmp;
      });
    }
    return list;
  }, [rawRows, showDeleted, meta.softDelete, search, sortCol, sortAsc]);

  const visibleCols = useMemo(() => {
    const fromMeta = meta.columns.map((c) => c.name);
    if (filteredRows.length === 0) return fromMeta;
    const keys = Object.keys(filteredRows[0]);
    const ordered = fromMeta.filter((c) => keys.includes(c));
    return ordered.length ? ordered.slice(0, 8) : keys.slice(0, 8);
  }, [meta, filteredRows]);

  const openCreateModal = () => {
    const sample: DbRow = {};
    meta.columns.forEach((c) => {
      if (c.name === meta.primaryKey) return;
      if (c.type.includes('NUMERIC') || c.type.includes('INT') || c.type.includes('BIGINT')) sample[c.name] = 0;
      else if (c.type.includes('BOOLEAN')) sample[c.name] = false;
      else if (c.type.includes('JSON')) sample[c.name] = {};
      else if (c.type.includes('TIMESTAMPTZ')) sample[c.name] = new Date().toISOString();
      else sample[c.name] = '';
    });
    setEditingRow({ mode: 'create', draftJson: JSON.stringify(sample, null, 2) });
  };

  const openEditModal = (row: DbRow) => {
    setEditingRow({
      mode: 'edit',
      pkValue: String(row[meta.primaryKey]),
      draftJson: JSON.stringify(row, null, 2),
    });
  };

  const handleSaveRow = async () => {
    if (!editingRow) return;
    try {
      const parsed = JSON.parse(editingRow.draftJson) as DbRow;
      if (editingRow.mode === 'create') {
        const ok = await insertRow(selectedTable, parsed);
        if (ok) setEditingRow(null);
      } else if (editingRow.pkValue) {
        const ok = await updateRow(selectedTable, editingRow.pkValue, parsed);
        if (ok) {
          pushToast('success', `Updated row in ${selectedTable}`);
          setEditingRow(null);
        }
      }
    } catch (err) {
      pushToast('error', 'Invalid JSON payload', err instanceof Error ? err.message : 'Check syntax');
    }
  };

  const handleSort = (col: string) => {
    if (sortCol === col) setSortAsc(!sortAsc);
    else {
      setSortCol(col);
      setSortAsc(true);
    }
  };

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const toggleSelectAll = () => {
    if (selectedIds.length === filteredRows.length) setSelectedIds([]);
    else setSelectedIds(filteredRows.map((r) => String(r[meta.primaryKey])));
  };

  const handleImportJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result));
        importSnapshot(parsed);
      } catch {
        pushToast('error', 'Import failed', 'File is not valid Zuppi JSON snapshot.');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const handleRunSql = () => {
    if (conn.mode === 'live') {
      pushToast('info', 'Sandbox SQL Engine', 'For live DDL/DML writes, use Supabase SQL Editor or the RPC Launcher below.');
    }
    setSqlResult(runSandboxSql(sqlText, db));
  };

  const runRpc = async (name: string) => {
    const argsRaw = rpcArgs[name] ?? {};
    const parsedArgs: Record<string, unknown> = {};
    const spec = RPC_CATALOG.find((r) => r.name === name);
    spec?.params.forEach((p) => {
      const val = argsRaw[p.key];
      if (val !== undefined && val !== '') {
        parsedArgs[p.key] = p.type === 'number' ? Number(val) : val;
      }
    });
    const res = await invokeRpc(name, parsedArgs);
    setRpcOutput({
      name,
      ok: res.ok,
      durationMs: res.durationMs,
      payload: JSON.stringify(res.ok ? res.data : { error: res.error }, null, 2),
    });
  };

  const groupedTables = (['PERSONAL', 'FAMILY', 'SYSTEM', 'ADMIN'] as const).map((g) => ({
    group: g,
    items: TABLE_CATALOG.filter((t) => t.group === g),
  }));

  return (
    <div className="col-lg">
      <div className="page-hero">
        <div>
          <h1>Database Studio</h1>
          <p className="page-hero-desc">
            Inspect, create, edit, soft-delete, restore, export, and query all 16 core Supabase tables plus 5 admin control tables.
          </p>
        </div>
        <div className="page-hero-actions">
          <div className="tabs">
            <button className={`tab-btn ${subTab === 'browser' ? 'active' : ''}`} onClick={() => setSubTab('browser')}>
              <Database size={13} /> Tables
            </button>
            <button className={`tab-btn ${subTab === 'sql' ? 'active' : ''}`} onClick={() => setSubTab('sql')}>
              <Code2 size={13} /> SQL &amp; RPC
            </button>
            <button className={`tab-btn ${subTab === 'schema' ? 'active' : ''}`} onClick={() => setSubTab('schema')}>
              <Shield size={13} /> Schema &amp; RLS
            </button>
            <button className={`tab-btn ${subTab === 'migrations' ? 'active' : ''}`} onClick={() => setSubTab('migrations')}>
              <Download size={13} /> Backup &amp; SQL
            </button>
          </div>
        </div>
      </div>

      {subTab === 'browser' && (
        <div className="grid-db">
          <div className="card" style={{ padding: 12 }}>
            <div className="db-table-list">
              {groupedTables.map(({ group, items }) => (
                <div key={group} style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
                  <div className="nav-group-label" style={{ paddingLeft: 8 }}>{group}</div>
                  {items.map((t) => {
                    const count = (db[t.name] ?? []).length;
                    const acc = tableAccess[t.name];
                    return (
                      <button
                        key={t.name}
                        className={`db-table-btn ${selectedTable === t.name ? 'active' : ''}`}
                        onClick={() => {
                          setSelectedTable(t.name);
                          setSelectedIds([]);
                          setSortCol('');
                        }}
                      >
                        <span className="truncate">{t.name}</span>
                        <span className="row" style={{ gap: 4 }}>
                          {acc === 'missing' && <span className="status-dot error" title="Missing migration" />}
                          {acc === 'denied' && <span className="status-dot sandbox" title="RLS restricted" />}
                          <span className="nav-badge">{count}</span>
                        </span>
                      </button>
                    );
                  })}
                </div>
              ))}
            </div>
          </div>

          <div className="card col-lg" style={{ minWidth: 0 }}>
            <div className="row-between">
              <div>
                <div className="row" style={{ gap: 8 }}>
                  <h2 className="mono" style={{ fontSize: 18 }}>public.{meta.name}</h2>
                  {meta.realtime && <span className="chip accent">Realtime</span>}
                  {meta.softDelete && <span className="chip info">Soft Delete</span>}
                  <span className="chip">{filteredRows.length} rows</span>
                </div>
                <p className="text-sm text-muted" style={{ marginTop: 3 }}>{meta.description}</p>
              </div>
              <div className="row-wrap">
                <button className="btn btn-sm" onClick={() => downloadFile(`${meta.name}.csv`, rowsToCsv(filteredRows), 'text/csv')}>
                  <Download size={13} /> CSV
                </button>
                <button className="btn btn-sm" onClick={() => downloadFile(`${meta.name}.json`, JSON.stringify(filteredRows, null, 2))}>
                  <Download size={13} /> JSON
                </button>
                <button className="btn btn-sm btn-primary" onClick={openCreateModal}>
                  <Plus size={14} /> Insert Row
                </button>
              </div>
            </div>

            <div className="row-between">
              <div className="search-wrap" style={{ flex: 1, maxWidth: 360 }}>
                <Search size={14} />
                <input
                  className="input"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder={`Filter public.${meta.name}...`}
                />
              </div>
              <div className="row-wrap">
                {meta.softDelete && (
                  <label className="row text-sm text-sec" style={{ cursor: 'pointer' }}>
                    <input type="checkbox" checked={showDeleted} onChange={(e) => setShowDeleted(e.target.checked)} />
                    Show soft-deleted
                  </label>
                )}
                {selectedIds.length > 0 && (
                  <div className="row">
                    <span className="chip accent"><CheckSquare size={12} /> {selectedIds.length} selected</span>
                    <button
                      className="btn btn-sm btn-danger"
                      onClick={() => {
                        void bulkDeleteRows(selectedTable, selectedIds, false);
                        setSelectedIds([]);
                      }}
                    >
                      <Trash2 size={13} /> Delete Selected
                    </button>
                  </div>
                )}
              </div>
            </div>

            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th style={{ width: 34 }}>
                      <input
                        type="checkbox"
                        checked={filteredRows.length > 0 && selectedIds.length === filteredRows.length}
                        onChange={toggleSelectAll}
                        aria-label="Select all rows"
                      />
                    </th>
                    {visibleCols.map((col) => (
                      <th key={col} className="sortable" onClick={() => handleSort(col)}>
                        {col} {sortCol === col ? (sortAsc ? '↑' : '↓') : ''}
                      </th>
                    ))}
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredRows.length === 0 ? (
                    <tr>
                      <td colSpan={visibleCols.length + 2} className="empty-state">
                        No rows match this filter in public.{meta.name}.
                      </td>
                    </tr>
                  ) : (
                    filteredRows.map((row) => {
                      const pkVal = String(row[meta.primaryKey]);
                      const isDeleted = row.is_deleted === true;
                      return (
                        <tr key={pkVal} className={isDeleted ? 'deleted-row' : ''}>
                          <td>
                            <input
                              type="checkbox"
                              checked={selectedIds.includes(pkVal)}
                              onChange={() => toggleSelect(pkVal)}
                              aria-label={`Select row ${pkVal}`}
                            />
                          </td>
                          {visibleCols.map((col) => {
                            const val = row[col];
                            let display = '—';
                            if (val === null || val === undefined) display = 'null';
                            else if (typeof val === 'boolean') display = val ? 'true' : 'false';
                            else if (typeof val === 'object') display = JSON.stringify(val);
                            else display = String(val);
                            return (
                              <td key={col} className={col === meta.primaryKey || col.includes('id') ? 'mono text-xs' : 'tabular'} title={display}>
                                {typeof val === 'boolean' ? (
                                  <span className={`chip ${val ? (col === 'is_deleted' ? 'expense' : 'income') : ''}`}>{display}</span>
                                ) : (
                                  display
                                )}
                              </td>
                            );
                          })}
                          <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                            <div className="row" style={{ justifyContent: 'flex-end', gap: 4 }}>
                              <button className="btn btn-ghost btn-icon sm" title="Edit JSON" onClick={() => openEditModal(row)}>
                                <Edit3 size={13} />
                              </button>
                              {isDeleted ? (
                                <button className="btn btn-ghost btn-icon sm" title="Restore row" onClick={() => void restoreRow(selectedTable, pkVal)}>
                                  <RotateCcw size={13} className="text-income" />
                                </button>
                              ) : (
                                <button className="btn btn-ghost btn-icon sm" title={meta.softDelete ? 'Soft delete' : 'Delete'} onClick={() => void deleteRow(selectedTable, pkVal, false)}>
                                  <Trash2 size={13} className="text-expense" />
                                </button>
                              )}
                            </div>
                          </td>
                        </tr>
                      );
                    })
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {subTab === 'sql' && (
        <div className="grid-asym">
          <div className="card col-lg">
            <div className="card-header" style={{ marginBottom: 0 }}>
              <div>
                <div className="card-title">SQL Query Console</div>
                <div className="card-subtitle">Sandbox executes SELECT / WHERE / ORDER BY / LIMIT / COUNT(*) locally against live state</div>
              </div>
              <button className="btn btn-primary btn-sm" onClick={handleRunSql}>
                <Play size={13} /> Run Query
              </button>
            </div>
            <div className="row-wrap">
              {[
                'SELECT title, category, amount FROM transactions WHERE amount > 1000 ORDER BY amount DESC;',
                'SELECT COUNT(*) FROM family_transactions;',
                'SELECT flag_key, is_enabled, rollout_pct FROM feature_flags;',
                'SELECT title, amount, next_due_date FROM auto_pay_reminders WHERE is_paused = false;',
              ].map((preset, i) => (
                <button key={i} className="pill-btn mono text-xs" onClick={() => setSqlText(preset)}>
                  Snippet {i + 1}
                </button>
              ))}
            </div>
            <textarea className="sql-editor" value={sqlText} onChange={(e) => setSqlText(e.target.value)} />
            {sqlResult && (
              <div className="col">
                <div className="row-between">
                  <span className={`chip ${sqlResult.ok ? 'income' : 'expense'}`}>{sqlResult.message}</span>
                  <span className="mono text-xs text-muted">{sqlResult.durationMs} ms</span>
                </div>
                {sqlResult.ok && sqlResult.rows.length > 0 && (
                  <div className="table-scroll" style={{ maxHeight: 320 }}>
                    <table className="data-table">
                      <thead>
                        <tr>
                          {sqlResult.columns.map((c) => <th key={c}>{c}</th>)}
                        </tr>
                      </thead>
                      <tbody>
                        {sqlResult.rows.map((r, i) => (
                          <tr key={i}>
                            {sqlResult.columns.map((c) => (
                              <td key={c} className="mono text-xs">{typeof r[c] === 'object' ? JSON.stringify(r[c]) : String(r[c] ?? 'null')}</td>
                            ))}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            )}
          </div>

          <div className="card col-lg">
            <div>
              <div className="card-title">Stored Procedure (RPC) Launcher</div>
              <div className="card-subtitle">Invoke real Zuppi PostgreSQL SECURITY DEFINER functions</div>
            </div>
            <div className="col" style={{ gap: 10, maxHeight: 460, overflowY: 'auto' }}>
              {RPC_CATALOG.map((rpc) => (
                <div key={rpc.name} className="surface-sub col" style={{ gap: 8 }}>
                  <div className="row-between">
                    <span className="mono fw-700 text-sm text-accent">{rpc.name}()</span>
                    {rpc.dangerous && <span className="chip expense">Destructive</span>}
                  </div>
                  <p className="text-xs text-muted">{rpc.description}</p>
                  {rpc.params.map((p) => (
                    <input
                      key={p.key}
                      className="input mono text-xs"
                      placeholder={`${p.key} (${p.placeholder})`}
                      value={rpcArgs[rpc.name]?.[p.key] ?? ''}
                      onChange={(e) =>
                        setRpcArgs((prev) => ({
                          ...prev,
                          [rpc.name]: { ...(prev[rpc.name] ?? {}), [p.key]: e.target.value },
                        }))
                      }
                    />
                  ))}
                  <button
                    className={`btn btn-sm ${rpc.dangerous ? 'btn-danger' : 'btn-primary'}`}
                    onClick={() => void runRpc(rpc.name)}
                  >
                    <Play size={12} /> {conn.mode === 'live' ? 'Execute Live RPC' : 'Simulate RPC'}
                  </button>
                </div>
              ))}
            </div>
            {rpcOutput && (
              <div className="col">
                <div className="row-between text-xs">
                  <span className={`chip ${rpcOutput.ok ? 'income' : 'expense'}`}>{rpcOutput.name}() · {rpcOutput.ok ? 'OK' : 'ERROR'}</span>
                  <span className="mono text-muted">{rpcOutput.durationMs} ms</span>
                </div>
                <pre className="code-box" style={{ maxHeight: 200 }}>{rpcOutput.payload}</pre>
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'schema' && (
        <div className="grid-2">
          {TABLE_CATALOG.map((t) => (
            <div key={t.name} className="card col">
              <div className="row-between">
                <div>
                  <div className="mono fw-700">public.{t.name}</div>
                  <div className="text-xs text-muted">{t.description}</div>
                </div>
                <span className="chip">{t.group}</span>
              </div>
              <div className="row-wrap" style={{ gap: 5 }}>
                {t.columns.map((c) => (
                  <span key={c.name} className="chip mono" style={{ fontSize: 10.5 }}>
                    {c.name}: <span className="text-accent">{c.type}</span>
                  </span>
                ))}
              </div>
              <div className="col" style={{ gap: 4, borderTop: '1px solid var(--border-subtle)', paddingTop: 8 }}>
                <div className="text-xs fw-700 text-muted">RLS Policies</div>
                {t.rlsPolicies.map((p) => (
                  <div key={p.name} className="text-xs mono" style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <span className="chip info" style={{ padding: '1px 6px' }}>{p.op}</span>
                    <span className="text-sec">{p.rule}</span>
                  </div>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}

      {subTab === 'migrations' && (
        <div className="grid-2">
          <div className="card col-lg">
            <div>
              <div className="card-title">Full Database Backup &amp; Restore</div>
              <div className="card-subtitle">Export or restore all 21 tables as JSON snapshot</div>
            </div>
            <div className="row-wrap">
              <button
                className="btn btn-primary"
                onClick={() => downloadFile(`zuppi-db-backup-${new Date().toISOString().slice(0, 10)}.json`, JSON.stringify(db, null, 2))}
              >
                <Download size={15} /> Export Full JSON Snapshot
              </button>
              <label className="btn" style={{ cursor: 'pointer' }}>
                <Upload size={15} /> Import JSON Backup
                <input type="file" accept=".json" onChange={handleImportJson} style={{ display: 'none' }} />
              </label>
            </div>
            <div className="col" style={{ gap: 8 }}>
              <div className="text-sm fw-700">Repository Migration Files</div>
              {SCHEMA_MIGRATIONS.map((m) => (
                <div key={m.file} className="surface-sub row-between">
                  <div>
                    <div className="fw-600 text-sm">{m.label}</div>
                    <div className="text-xs text-muted mono">{m.file} — {m.desc}</div>
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="card col-lg">
            <div className="row-between">
              <div>
                <div className="card-title">Admin Dashboard SQL (Migration 005)</div>
                <div className="card-subtitle">Additive &amp; idempotent — safe on existing production DBs</div>
              </div>
              <button
                className="btn btn-sm"
                onClick={() => {
                  void navigator.clipboard.writeText(MIGRATION_005_SQL);
                  pushToast('success', 'Copied migration summary to clipboard');
                }}
              >
                <Copy size={13} /> Copy
              </button>
            </div>
            <pre className="code-box">{MIGRATION_005_SQL}</pre>
            <div className="text-xs text-muted">
              Full runnable SQL lives in <span className="mono">supabase/migrations/005_admin_dashboard.sql</span> in your repo.
            </div>
          </div>
        </div>
      )}

      {/* Create / Edit JSON Row Modal */}
      <Modal
        open={!!editingRow}
        title={editingRow?.mode === 'create' ? `Insert into public.${meta.name}` : `Edit row in public.${meta.name}`}
        subtitle={editingRow?.pkValue ? `Primary key (${meta.primaryKey}): ${editingRow.pkValue}` : 'Provide JSON payload matching table schema'}
        wide
        onClose={() => setEditingRow(null)}
        footer={
          <>
            <button className="btn" onClick={() => setEditingRow(null)}>Cancel</button>
            <button className="btn btn-primary" onClick={() => void handleSaveRow()}>
              {editingRow?.mode === 'create' ? 'Insert Row' : 'Save Changes'}
            </button>
          </>
        }
      >
        <textarea
          className="sql-editor"
          style={{ minHeight: 300 }}
          value={editingRow?.draftJson ?? ''}
          onChange={(e) => setEditingRow((prev) => (prev ? { ...prev, draftJson: e.target.value } : null))}
        />
      </Modal>
    </div>
  );
};
