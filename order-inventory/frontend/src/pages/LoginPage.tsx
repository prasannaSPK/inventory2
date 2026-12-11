import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth';
import { errorMessage } from '../api';

const DEMO = [
  { email: 'alice@shop.test', label: 'Alice (customer)' },
  { email: 'bob@shop.test', label: 'Bob (customer)' },
  { email: 'admin@shop.test', label: 'Admin' },
];

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('alice@shop.test');
  const [password, setPassword] = useState('Password123!');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(email, password);
      navigate('/products');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card narrow">
      <h2>Log in</h2>
      <form onSubmit={submit} className="form">
        <label>Email<input value={email} onChange={(e) => setEmail(e.target.value)} type="email" required /></label>
        <label>Password<input value={password} onChange={(e) => setPassword(e.target.value)} type="password" required /></label>
        {error && <div className="alert error">{error}</div>}
        <button disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
      </form>
      <p className="muted">Demo accounts (password <code>Password123!</code>):</p>
      <div className="row">
        {DEMO.map((d) => <button key={d.email} className="secondary" onClick={() => setEmail(d.email)}>{d.label}</button>)}
      </div>
    </div>
  );
}
