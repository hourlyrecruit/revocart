const BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/$/,'');
const TOKEN_KEY = 'revocart.accessToken';
const REFRESH_KEY = 'revocart.refreshToken';
let accessToken = null;
let refreshToken = null;
try { accessToken = sessionStorage.getItem(TOKEN_KEY) || null; } catch { accessToken = null; }
try { refreshToken = sessionStorage.getItem(REFRESH_KEY) || null; } catch { refreshToken = null; }

export const getAccessToken = () => accessToken;
export const setAccessToken = token => {
  accessToken = token || null;
  try {
    if (accessToken) sessionStorage.setItem(TOKEN_KEY, accessToken);
    else sessionStorage.removeItem(TOKEN_KEY);
  } catch {}
};

export const getRefreshToken = () => refreshToken;
export const setRefreshToken = token => {
  refreshToken = token || null;
  try {
    if (refreshToken) sessionStorage.setItem(REFRESH_KEY, refreshToken);
    else sessionStorage.removeItem(REFRESH_KEY);
  } catch {}
};

let refreshingPromise = null;
async function refreshAccessToken() {
  if (!refreshToken) throw new Error('No Refresh Token Available.');
  if (refreshingPromise) return refreshingPromise;
  refreshingPromise = (async () => {
    const response = await fetch(BASE_URL + '/auth/token/refresh', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken })
    });
    const text = await response.text().catch(() => '');
    const data = text ? (() => { try { return JSON.parse(text); } catch { return null; } })() : null;
    if (!response.ok) {
      setAccessToken(null);
      setRefreshToken(null);
      const message = (data && (data.message || data.error || data.detail)) || 'Session Expired. Please Sign In Again.';
      throw new Error(message);
    }
    if (data?.accessToken) setAccessToken(data.accessToken);
    if (data?.refreshToken) setRefreshToken(data.refreshToken);
    return getAccessToken();
  })();
  try { return await refreshingPromise; }
  finally { refreshingPromise = null; }
}

export async function apiRequest(endpoint, options = {}) {
  const attempt = async (isRetry) => {
    const response = await fetch(BASE_URL + endpoint, {
      credentials: 'include', ...options,
      headers: {
        'Content-Type': 'application/json',
        ...(getAccessToken() ? { Authorization: 'Bearer ' + getAccessToken() } : {}),
        ...options.headers
      }
    });
    if (response.status === 401 && !isRetry && endpoint !== '/auth/token/refresh' && getRefreshToken()) {
      try {
        await refreshAccessToken();
      } catch (e) {
        throw e;
      }
      return attempt(true);
    }
    if (response.status === 204) return null;
    const text = await response.text().catch(() => '');
    const data = text ? (() => { try { return JSON.parse(text); } catch { return text; } })() : null;
    if (!response.ok) {
      const message = (data && (data.message || data.error || data.detail)) || 'Request Failed (' + response.status + ')';
      throw new Error(message);
    }
    return data;
  };
  return attempt(false);
}