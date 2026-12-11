import { NavLink, Navigate, Route, Routes } from 'react-router-dom';
import type { ReactElement } from 'react';
import { useAuth } from './auth';
import LoginPage from './pages/LoginPage';
import ProductsPage from './pages/ProductsPage';
import CartPage from './pages/CartPage';
import OrdersPage from './pages/OrdersPage';
import AdminPage from './pages/AdminPage';
import RaceDemoPage from './pages/RaceDemoPage';

function RequireRole({ role, children }: { role?: 'ADMIN' | 'CUSTOMER'; children: ReactElement }) {
  const { user } = useAuth();
  if (!user) return <Navigate to="/login" replace />;
  if (role && user.role !== role) return <div className="container"><div className="alert error">403 – this page requires the {role} role.</div></div>;
  return children;
}

export default function App() {
  const { user, logout } = useAuth();
  return (
    <>
      <header className="topbar">
        <span className="brand">🛒 Order &amp; Inventory</span>
        <nav>
          <NavLink to="/products">Products</NavLink>
          {user?.role === 'CUSTOMER' && <NavLink to="/cart">Cart</NavLink>}
          {user && <NavLink to="/orders">Orders</NavLink>}
          {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
          <NavLink to="/race-demo" className="demo-link">⚡ Race demo</NavLink>
        </nav>
        <span className="spacer" />
        {user ? (
          <span className="who">
            {user.fullName} <span className="badge">{user.role}</span>
            <button className="link" onClick={() => void logout()}>Log out</button>
          </span>
        ) : (
          <NavLink to="/login">Log in</NavLink>
        )}
      </header>
      <main className="container">
        <Routes>
          <Route path="/" element={<Navigate to="/products" replace />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/products" element={<ProductsPage />} />
          <Route path="/cart" element={<RequireRole role="CUSTOMER"><CartPage /></RequireRole>} />
          <Route path="/orders" element={<RequireRole><OrdersPage /></RequireRole>} />
          <Route path="/admin" element={<RequireRole role="ADMIN"><AdminPage /></RequireRole>} />
          <Route path="/race-demo" element={<RaceDemoPage />} />
          <Route path="*" element={<div>Not found</div>} />
        </Routes>
      </main>
    </>
  );
}
