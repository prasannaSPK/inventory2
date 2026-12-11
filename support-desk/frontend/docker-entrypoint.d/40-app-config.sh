#!/bin/sh
# Writes runtime config for the SPA from environment variables (runs before nginx starts).
set -eu
cat > /usr/share/nginx/html/config.js <<JS
window.__APP_CONFIG__ = { apiUrl: '${API_URL}' };
JS
echo "app-config: apiUrl=${API_URL}"
