import { useEffect, useState } from 'react';
import { request, money, errorMessage } from '../api';
import { useAuth } from '../auth';
import type { Page, Product } from '../types';

export default function ProductsPage() {
  const { user, api } = useAuth();
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<Product> | null>(null);
  const [msg, setMsg] = useState<{ kind: 'ok' | 'error'; text: string } | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      request<Page<Product>>(`/api/products?page=${page}&size=8&q=${encodeURIComponent(q)}`)
        .then(setData)
        .catch((e) => setMsg({ kind: 'error', text: errorMessage(e) }));
    }, 250);
    return () => clearTimeout(t);
  }, [q, page]);

  async function addToCart(p: Product) {
    try {
      await api(`/api/cart/items/${p.id}`, { method: 'PUT', body: { quantity: 1 } });
      setMsg({ kind: 'ok', text: `Added “${p.name}” to cart` });
    } catch (e) {
      setMsg({ kind: 'error', text: errorMessage(e) });
    }
  }

  return (
    <>
      <div className="row between">
        <h2>Products</h2>
        <input placeholder="Search name or SKU…" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
      </div>
      {msg && <div className={`alert ${msg.kind}`}>{msg.text}</div>}
      <div className="grid">
        {data?.content.map((p) => (
          <div key={p.id} className="card product">
            <div className="muted small">{p.sku}</div>
            <h3>{p.name}</h3>
            <p className="muted">{p.description}</p>
            <div className="row between">
              <strong>{money(p.price)}</strong>
              <span className={p.stock === 0 ? 'badge danger' : p.stock <= 3 ? 'badge warn' : 'badge ok'}>
                {p.stock === 0 ? 'Out of stock' : `${p.stock} in stock`}
              </span>
            </div>
            {user?.role === 'CUSTOMER' && (
              <button disabled={p.stock === 0} onClick={() => void addToCart(p)}>Add to cart</button>
            )}
          </div>
        ))}
      </div>
      {data && data.totalPages > 1 && (
        <div className="row center">
          <button className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>‹ Prev</button>
          <span>Page {page + 1} / {data.totalPages}</span>
          <button className="secondary" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next ›</button>
        </div>
      )}
    </>
  );
}
