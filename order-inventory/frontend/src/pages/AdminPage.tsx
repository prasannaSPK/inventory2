import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { errorMessage, money } from '../api';
import { useAuth } from '../auth';
import type { Page, Product } from '../types';

interface Draft { name: string; price: string; active: boolean; version: number }

export default function AdminPage() {
  const { api } = useAuth();
  const [products, setProducts] = useState<Product[]>([]);
  const [msg, setMsg] = useState<{ kind: 'ok' | 'error'; text: string } | null>(null);
  const [editing, setEditing] = useState<Record<number, Draft>>({});
  const [form, setForm] = useState({ sku: '', name: '', description: '', price: '', stock: '' });

  const load = useCallback(
    () => api<Page<Product>>('/api/admin/products?size=100').then((p) => setProducts(p.content)),
    [api]);
  useEffect(() => { load().catch((e) => setMsg({ kind: 'error', text: errorMessage(e) })); }, [load]);

  async function run(action: () => Promise<unknown>, ok: string) {
    try {
      await action();
      setMsg({ kind: 'ok', text: ok });
      await load();
    } catch (e) {
      setMsg({ kind: 'error', text: errorMessage(e) });
    }
  }

  const setStock = (p: Product, stock: number) =>
    run(() => api(`/api/admin/products/${p.id}/stock`, { method: 'PATCH', body: { stock } }), `Stock of ${p.sku} set to ${stock}`);

  const save = (p: Product) => {
    const d = editing[p.id];
    return run(async () => {
      await api(`/api/admin/products/${p.id}`, {
        method: 'PUT',
        body: { name: d.name, description: p.description, price: Number(d.price), active: d.active, version: d.version },
      });
      setEditing(({ [p.id]: _, ...rest }) => rest);
    }, `Saved ${p.sku} (optimistic lock version ${d.version} accepted)`);
  };

  async function create(e: FormEvent) {
    e.preventDefault();
    await run(() => api('/api/admin/products', {
      method: 'POST',
      body: { ...form, price: Number(form.price), stock: Number(form.stock) },
    }), `Created ${form.sku}`);
  }

  return (
    <>
      <div className="row between">
        <h2>Inventory admin</h2>
        <button onClick={() => void run(() => api('/api/admin/demo/reset-race?stock=1', { method: 'POST' }), 'Race-demo product reset to stock = 1')}>
          Reset race-demo stock to 1
        </button>
      </div>
      {msg && <div className={`alert ${msg.kind}`}>{msg.text}</div>}
      <div className="card">
        <table>
          <thead><tr><th>SKU</th><th>Name</th><th>Price</th><th>Stock</th><th>Active</th><th>Version</th><th /></tr></thead>
          <tbody>
            {products.map((p) => {
              const d = editing[p.id];
              return (
                <tr key={p.id}>
                  <td>{p.sku}</td>
                  <td>{d ? <input value={d.name} onChange={(e) => setEditing({ ...editing, [p.id]: { ...d, name: e.target.value } })} /> : p.name}</td>
                  <td>{d ? <input className="qty" value={d.price} onChange={(e) => setEditing({ ...editing, [p.id]: { ...d, price: e.target.value } })} /> : money(p.price)}</td>
                  <td>
                    <input className="qty" type="number" min={0} defaultValue={p.stock} key={`${p.id}-${p.stock}`}
                      onBlur={(e) => Number(e.target.value) !== p.stock && void setStock(p, Number(e.target.value))} />
                  </td>
                  <td>{d ? <input type="checkbox" checked={d.active} onChange={(e) => setEditing({ ...editing, [p.id]: { ...d, active: e.target.checked } })} /> : p.active ? 'yes' : 'no'}</td>
                  <td>{p.version}</td>
                  <td>
                    {d ? (
                      <>
                        <button onClick={() => void save(p)}>Save</button>
                        <button className="link" onClick={() => setEditing(({ [p.id]: _, ...rest }) => rest)}>Cancel</button>
                      </>
                    ) : (
                      <button className="secondary" onClick={() => setEditing({ ...editing, [p.id]: { name: p.name, price: String(p.price), active: p.active, version: p.version } })}>Edit</button>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        <p className="muted small">Tip: open Edit in two tabs and save both – the second save gets <code>409 CONCURRENT_MODIFICATION</code> (optimistic locking with <code>@Version</code>).</p>
      </div>
      <div className="card">
        <h3>New product</h3>
        <form className="form inline" onSubmit={create}>
          <input placeholder="SKU (A-Z0-9-)" value={form.sku} onChange={(e) => setForm({ ...form, sku: e.target.value })} />
          <input placeholder="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          <input placeholder="Description" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
          <input placeholder="Price" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} />
          <input placeholder="Stock" value={form.stock} onChange={(e) => setForm({ ...form, stock: e.target.value })} />
          <button>Create</button>
        </form>
        <p className="muted small">Submit it empty to see server-side Bean Validation errors (400 VALIDATION_FAILED).</p>
      </div>
    </>
  );
}
