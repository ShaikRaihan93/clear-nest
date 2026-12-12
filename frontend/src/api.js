let csrf = null;
let csrfRequest = null;
async function securityToken() {
  if (csrf) return csrf;
  if (!csrfRequest) csrfRequest = fetch('/api/auth/csrf', { credentials: 'same-origin' })
    .then(async r => { if (!r.ok) throw new Error('Unable to establish a secure session. Please refresh.'); return r.json(); })
    .then(token => { csrf = token; return token; }).finally(() => { csrfRequest = null; });
  return csrfRequest;
}
export async function api(path, options = {}) {
  const method = (options.method || 'GET').toUpperCase();
  const token = ['GET','HEAD','OPTIONS'].includes(method) ? null : await securityToken();
  const response = await fetch(`/api${path}`, { ...options, credentials: 'same-origin', headers: { 'Content-Type': 'application/json', ...(token ? { [token.headerName]: token.token } : {}), ...options.headers } });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    if (response.status === 401 && !path.startsWith('/auth/')) window.dispatchEvent(new Event('session-expired'));
    if (response.status === 403) csrf = null;
    throw new Error(data.message || `Request failed (${response.status}). Please try again.`);
  }
  if (/^\/auth\/(login|register|setup|logout)$/.test(path)) csrf = null;
  return response.status === 204 ? null : response.json();
}
