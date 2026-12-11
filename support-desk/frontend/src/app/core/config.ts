declare global {
  interface Window {
    __APP_CONFIG__?: { apiUrl?: string };
  }
}

/** API base URL from runtime config.js (Docker env) with a localhost fallback. */
export const API_URL: string = (window.__APP_CONFIG__?.apiUrl || 'http://localhost:8082').replace(/\/$/, '');
