import { useCallback, useEffect, useState } from 'react';
import { ApiError, errorMessage, money, newIdempotencyKey } from '../api';
import { useAuth } from '../auth';
import type { Cart, Order } from '../types';

const PENDING_KEY = 'pendingCheckoutKey';

/**
 * Checkout uses an Idempotency-Key that is generated ONCE per checkout attempt and persisted in
 * sessionStorage until the server confirms. A network error / double-click / page reload retry
 * re-sends the same key, so the server returns the original order instead of charging twice.
 */
export default function CartPage() {
  const { api } = useAuth();
  const [cart, setCart] = useState<Cart | null>(null);
  const [order, setOrder] = useState<Order | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [pendingKey, setPendingKey] = useState<string | null>(sessionStorage.getItem(PENDING_KEY));

  const load = useCallback(() => api<Cart>('/api/cart').then(setCart).catch((e) => setError(errorMessage(e))), [api]);
  useEffect(() => { void load(); }, [load]);

  async function setQty(productId: number, quantity: number) {
    try {
      setCart(quantity > 0
        ? await api<Cart>(`/api/cart/items/${productId}`, { method: 'PUT', body: { quantity } })
        : await api<Cart>(`/api/cart/items/${productId}`, { method: 'DELETE' }));
    } catch (e) { setError(errorMessage(e)); }
  }

  async function checkout() {
    const key = pendingKey ?? newIdempotencyKey('cart');
    sessionStorage.setItem(PENDING_KEY, key);
    setPendingKey(key);
    setBusy(true);
    setError(null);
    try {
      const o = await api<Order>('/api/orders/checkout', { method: 'POST', headers: { 'Idempotency-Key': key } });
      setOrder(o);
      sessionStorage.removeItem(PENDING_KEY);
      setPendingKey(null);
      await load();
    } catch (e) {
      // Business rejections are final -> drop the key so the next attempt is a NEW checkout.
      if (e instanceof ApiError && e.status >= 400 && e.status < 500) {
        sessionStorage.removeItem(PENDING_KEY);
        setPendingKey(null);
      }
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <h2>Your cart</h2>
      {error && <div className="alert error">{error}</div>}
      {order && (
        <div className="alert ok">
          Order <strong>#{order.id}</strong> confirmed – {money(order.total)} (key <code>{order.idempotencyKey}</code>)
        </div>
      )}
      {cart && cart.items.length === 0 && !order && <p className="muted">Cart is empty.</p>}
      {cart && cart.items.length > 0 && (
        <div className="card">
          <table>
            <thead><tr><th>Product</th><th>Price</th><th>Qty</th><th>Available</th><th>Total</th><th /></tr></thead>
            <tbody>
              {cart.items.map((l) => (
                <tr key={l.productId}>
                  <td>{l.name}<div className="muted small">{l.sku}</div></td>
                  <td>{money(l.unitPrice)}</td>
                  <td>
                    <input type="number" min={1} max={100} value={l.quantity} className="qty"
                      onChange={(e) => void setQty(l.productId, Number(e.target.value))} />
                  </td>
                  <td className={l.available < l.quantity ? 'danger-text' : ''}>{l.available}</td>
                  <td>{money(l.lineTotal)}</td>
                  <td><button className="link" onClick={() => void setQty(l.productId, 0)}>Remove</button></td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="row between">
            <strong>Total: {money(cart.total)}</strong>
            <button disabled={busy} onClick={() => void checkout()}>
              {busy ? 'Placing order…' : pendingKey ? 'Retry checkout (same key)' : 'Checkout'}
            </button>
          </div>
          {pendingKey && <p className="muted small">Pending Idempotency-Key: <code>{pendingKey}</code></p>}
        </div>
      )}
    </>
  );
}
