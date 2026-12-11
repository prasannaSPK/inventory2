import { useCallback, useEffect, useState } from 'react';
import { money, newIdempotencyKey, rawRequest, type ApiResult } from '../api';
import type { Order, Page, Problem, Product, TokenResponse } from '../types';

/**
 * Interview demo: two customers try to buy the LAST unit at the same instant.
 * Each panel holds its own independent session (access token in memory), so one browser window
 * can play both customers. "Race!" fires both checkouts in the same tick with Promise.all.
 */

const PASSWORD = 'Password123!';
const CUSTOMERS = [
  { email: 'alice@shop.test', name: 'Alice', color: '#2563eb' },
  { email: 'bob@shop.test', name: 'Bob', color: '#db2777' },
];

interface Attempt { key: string; status: number; ms: number; replayed: boolean; body: Order | Problem }
interface PanelState { token: string | null; orderCount: number | null; last: Attempt | null; retry: Attempt | null; error?: string }
interface LogLine { at: string; text: string; kind: 'ok' | 'error' | 'info' }

const isOrder = (b: Order | Problem): b is Order => typeof (b as Order).idempotencyKey === 'string';

export default function RaceDemoPage() {
  const [product, setProduct] = useState<Product | null>(null);
  const [panels, setPanels] = useState<PanelState[]>(CUSTOMERS.map(() => ({ token: null, orderCount: null, last: null, retry: null })));
  const [log, setLog] = useState<LogLine[]>([]);
  const [busy, setBusy] = useState(false);
  const [quantity] = useState(1);

  const addLog = (text: string, kind: LogLine['kind'] = 'info') =>
    setLog((l) => [{ at: new Date().toLocaleTimeString(), text, kind }, ...l].slice(0, 40));

  const refreshProduct = useCallback(async () => {
    const r = await rawRequest<Product>('/api/products/demo/race-product');
    if (r.status === 200) setProduct(r.data);
    return r.data;
  }, []);

  const countOrders = async (token: string) => {
    const r = await rawRequest<Page<unknown>>('/api/orders?size=1', { token });
    return r.status === 200 ? r.data.totalElements : null;
  };

  const loginAll = useCallback(async () => {
    const next = await Promise.all(CUSTOMERS.map(async (c) => {
      const r = await rawRequest<TokenResponse>('/api/auth/login', { method: 'POST', body: { email: c.email, password: PASSWORD } });
      if (r.status !== 200) return { token: null, orderCount: null, last: null, retry: null, error: `Login failed (${r.status})` };
      return { token: r.data.accessToken, orderCount: await countOrders(r.data.accessToken), last: null, retry: null };
    }));
    setPanels(next);
    addLog('Logged in Alice and Bob as two independent sessions');
  }, []);

  useEffect(() => {
    refreshProduct().catch(() => addLog('Backend not reachable – is order-inventory backend running?', 'error'));
    loginAll().catch(() => undefined);
  }, [refreshProduct, loginAll]);

  const toAttempt = (key: string, r: ApiResult<Order | Problem>): Attempt => ({
    key, status: r.status, ms: r.ms, replayed: r.headers.get('Idempotent-Replayed') === 'true', body: r.data,
  });

  async function updateCounts(states: PanelState[]) {
    const counts = await Promise.all(states.map((p) => (p.token ? countOrders(p.token) : Promise.resolve(null))));
    setPanels(states.map((p, i) => ({ ...p, orderCount: counts[i] })));
  }

  async function race() {
    if (!product) return;
    setBusy(true);
    addLog(`RACE! Both customers request ${quantity} × “${product.name}” (stock = ${product.stock})`);
    const keys = CUSTOMERS.map((c) => newIdempotencyKey(c.name.toLowerCase()));
    const body = { items: [{ productId: product.id, quantity }] };
    // Both requests are created in the same tick -> they hit the server concurrently.
    const results = await Promise.all(panels.map((p, i) =>
      rawRequest<Order | Problem>('/api/orders/checkout', { method: 'POST', token: p.token, body, headers: { 'Idempotency-Key': keys[i] } })));
    const attempts = results.map((r, i) => toAttempt(keys[i], r));
    attempts.forEach((a, i) => addLog(
      `${CUSTOMERS[i].name}: HTTP ${a.status} ${isOrder(a.body) ? `→ order #${a.body.id}` : `→ ${(a.body as Problem).code}`} (${a.ms} ms)`,
      a.status === 201 ? 'ok' : 'error'));
    const next = panels.map((p, i) => ({ ...p, last: attempts[i], retry: null }));
    await updateCounts(next);
    const fresh = await refreshProduct();
    addLog(`Remaining stock: ${fresh.stock}`);
    setBusy(false);
  }

  async function retry(i: number) {
    const p = panels[i];
    if (!p.last || !product) return;
    setBusy(true);
    const r = await rawRequest<Order | Problem>('/api/orders/checkout', {
      method: 'POST', token: p.token, body: { items: [{ productId: product.id, quantity }] }, headers: { 'Idempotency-Key': p.last.key },
    });
    const a = toAttempt(p.last.key, r);
    addLog(`${CUSTOMERS[i].name} retried with the SAME key: HTTP ${a.status}${a.replayed ? ' (Idempotent-Replayed: true)' : ''}${isOrder(a.body) ? ` → order #${a.body.id}` : ` → ${(a.body as Problem).code}`}`,
      a.status < 300 ? 'ok' : 'error');
    const next = panels.map((x, j) => (j === i ? { ...x, retry: a } : x));
    await updateCounts(next);
    await refreshProduct();
    setBusy(false);
  }

  async function resetStock(stock = 1) {
    setBusy(true);
    const admin = await rawRequest<TokenResponse>('/api/auth/login', { method: 'POST', body: { email: 'admin@shop.test', password: PASSWORD } });
    if (admin.status === 200) {
      const r = await rawRequest<Product>(`/api/admin/demo/reset-race?stock=${stock}`, { method: 'POST', token: admin.data.accessToken });
      addLog(r.status === 200 ? `Admin reset stock to ${stock}` : `Reset failed: HTTP ${r.status}`, r.status === 200 ? 'ok' : 'error');
      setPanels((ps) => ps.map((p) => ({ ...p, last: null, retry: null })));
      await refreshProduct();
    } else {
      addLog('Admin login failed', 'error');
    }
    setBusy(false);
  }

  return (
    <>
      <h2>⚡ Race-condition demo: two customers, one item</h2>
      <p className="muted">
        Both checkouts are fired at the same instant. The backend reserves stock with a single atomic
        <code> UPDATE … SET stock = stock - ? WHERE id = ? AND stock &gt;= ?</code> inside the checkout transaction,
        so exactly one wins (201) and the other gets <code>409 OUT_OF_STOCK</code>. Retrying the winner with the same
        <code> Idempotency-Key</code> returns the original order (200) – no duplicate order, no extra stock decrement.
      </p>

      <div className="card race-product">
        {product ? (
          <div className="row between">
            <div><div className="muted small">{product.sku}</div><h3>{product.name}</h3>{money(product.price)}</div>
            <div className={`stock-big ${product.stock === 0 ? 'zero' : ''}`}>{product.stock}<span>in stock</span></div>
          </div>
        ) : <span className="muted">Loading product…</span>}
        <div className="row">
          <button className="race-btn" disabled={busy || !product || panels.some((p) => !p.token)} onClick={() => void race()}>🏁 Race!</button>
          <button className="secondary" disabled={busy} onClick={() => void resetStock(1)}>↺ Reset stock to 1 (admin)</button>
          <button className="secondary" disabled={busy} onClick={() => void loginAll()}>Re-login customers</button>
        </div>
      </div>

      <div className="race-grid">
        {CUSTOMERS.map((c, i) => {
          const p = panels[i];
          return (
            <div key={c.email} className="card panel" style={{ borderTopColor: c.color }}>
              <div className="row between">
                <h3 style={{ color: c.color }}>{c.name}</h3>
                <span className="badge">{p.token ? 'logged in' : 'not logged in'}</span>
              </div>
              <div className="muted small">{c.email} · orders: <strong>{p.orderCount ?? '–'}</strong></div>
              {p.error && <div className="alert error">{p.error}</div>}
              <AttemptView title="Checkout" a={p.last} />
              {p.last && (
                <>
                  <button className="secondary" disabled={busy} onClick={() => void retry(i)}>↻ Retry same checkout (same key)</button>
                  <AttemptView title="Retry" a={p.retry} original={p.last} />
                </>
              )}
            </div>
          );
        })}
      </div>

      <div className="card">
        <h3>Event log</h3>
        <ul className="log">
          {log.map((l, i) => <li key={i} className={l.kind}><span className="muted">{l.at}</span> {l.text}</li>)}
        </ul>
      </div>
      <p className="muted small">Note: this page logs in demo accounts in the background, which replaces the refresh cookie of the main app session.</p>
    </>
  );
}

function AttemptView({ title, a, original }: { title: string; a: Attempt | null; original?: Attempt }) {
  if (!a) return null;
  const ok = a.status < 300;
  const sameOrder = original && isOrder(a.body) && isOrder(original.body) && a.body.id === original.body.id;
  return (
    <div className={`attempt ${ok ? 'ok' : 'error'}`}>
      <div className="row between">
        <strong>{title}: HTTP {a.status} {a.status === 201 ? 'Created' : a.status === 200 ? 'OK' : a.status === 409 ? 'Conflict' : ''}</strong>
        <span className="muted small">{a.ms} ms</span>
      </div>
      {isOrder(a.body)
        ? <div>✅ Order <strong>#{a.body.id}</strong> · {money(a.body.total)}{a.replayed && <span className="badge ok">Idempotent replay</span>}{sameOrder && <span className="badge ok">same order id</span>}</div>
        : <div>❌ <code>{(a.body as Problem).code}</code> – {(a.body as Problem).detail}</div>}
      <div className="muted small">Idempotency-Key: <code>{a.key}</code></div>
    </div>
  );
}
