export const API_BASE = '/api/v1';

export const session = {
    get token() {
        return sessionStorage.getItem('ee.token');
    },
    save(data) {
        sessionStorage.setItem('ee.token', data.accessToken);
    },
    clear() {
        sessionStorage.removeItem('ee.token');
    }
};

export function query(values) {
    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(values)) {
        if (value !== '' && value !== null && value !== undefined) {
            params.set(key, value);
        }
    }
    return params.toString() ? '?' + params : '';
}

const errorLabels = {
    invalid_credentials: 'Invalid email or password.',
    account_blocked: 'Account blocked.',
    email_already_used: 'Email is already registered.',
    unauthorized: 'Please sign in again.',
    forbidden: 'You do not have permission for this action.',
    validation_error: 'Check the submitted fields.',
    malformed_request: 'Invalid request.',
    too_many_requests: 'Too many requests. Try again later.'
};

export async function api(path, { method = 'GET', body, auth = true, signal } = {}) {
    const headers = { Accept: 'application/json' };
    const multipart = body instanceof FormData;
    if (body !== undefined && !multipart) headers['Content-Type'] = 'application/json';
    if (auth && session.token) headers.Authorization = 'Bearer ' + session.token;

    let response;
    try {
        response = await fetch(API_BASE + path, {
            method, headers, signal,
            body: multipart ? body : body === undefined ? undefined : JSON.stringify(body)
        });
    } catch (error) {
        if (error.name === 'AbortError') throw error;
        throw new Error('Unable to connect to the server.');
    }
    if (response.status === 204) return null;
    const data = await response.json().catch(() => null);
    if (!response.ok) {
        const error = new Error(errorLabels[data?.error] || data?.message || data?.error || 'Request failed (' + response.status + ').');
        error.status = response.status;
        error.fields = data?.fieldErrors;
        error.trace = data?.traceId || response.headers.get('X-Trace-Id');
        error.retry = response.headers.get('Retry-After');
        if (auth && session.token && headers.Authorization === 'Bearer ' + session.token && response.status === 401) {
            session.clear();
            window.dispatchEvent(new Event('session-expired'));
        }
        throw error;
    }
    if (data === null) throw new Error('Unexpected server response.');
    return data;
}
