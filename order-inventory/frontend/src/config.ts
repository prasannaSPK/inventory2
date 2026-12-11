declare global {
  interface Window {
    __APP_CONFIG__?: { apiUrl?: string };
  }
}

/** Resolution order: runtime config.js (Docker env) -> VITE_API_URL (build time) -> localhost. */
export const API_URL: string = (
  window.__APP_CONFIG__?.apiUrl ||
  import.meta.env.VITE_API_URL ||
  'http://localhost:8081'
).replace(/\/$/, '');
