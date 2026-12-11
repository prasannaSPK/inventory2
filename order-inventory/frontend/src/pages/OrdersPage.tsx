import { useEffect, useState } from 'react';
import { errorMessage, money } from '../api';
import { useAuth } from '../auth';
import type { Order, OrderSummary, Page } from '../types';

export default function OrdersPage() {
  const { api, user } = useAuth();
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<OrderSummary> | null>(null);
  const [selected, setSelected] = useState<Order | null>(null);
  const [error, setError] = useState<string | null>(null);
  const base = user?.role === 'ADMIN' ? '/api/admin/orders' : '/api/orders';

  useEffect(() => {
    api<Page<OrderSummary>>(`${base}?page=${page}&size=10`).then(setData).catch((e) => setError(errorMessage(e)));
  }, [api, base, page]);

  async function open(id: number) {
    try { setSelected(await api<Order>(`/api/orders/${id}`)); } catch (e) { setError(errorMessage(e)); }
  }

  return (
    <>
      <h2>{user?.role === 'ADMIN' ? 'All orders' : 'My orders'}</h2>
      {error && <div className="alert error">{error}</div>}
      <div className="split">
        <div className="card">
          <table>
            <thead><tr><th>#</th><th>Date</th><th>Status</th><th>Total</th></tr></thead>
            <tbody>
              {data?.content.map((o) => (
                <tr key={o.id} className="clickable" onClick={() => void open(o.id)}>
                  <td>{o.id}</td><td>{new Date(o.createdAt).toLocaleString()}</td>
                  <td><span className="badge ok">{o.status}</span></td><td>{money(o.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {data && data.content.length === 0 && <p className="muted">No orders yet.</p>}
          {data && data.totalPages > 1 && (
            <div className="row center">
              <button className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>‹</button>
              <span>{page + 1} / {data.totalPages}</span>
              <button className="secondary" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>›</button>
            </div>
          )}
        </div>
        {selected && (
          <div className="card">
            <h3>Order #{selected.id}</h3>
            <p className="muted small">Idempotency-Key: <code>{selected.idempotencyKey}</code></p>
            <ul>
              {selected.items.map((i) => (
                <li key={i.productId}>{i.quantity} × {i.productName} @ {money(i.unitPrice)} = {money(i.lineTotal)}</li>
              ))}
            </ul>
            <strong>Total {money(selected.total)}</strong>
          </div>
        )}
      </div>
    </>
  );
}
