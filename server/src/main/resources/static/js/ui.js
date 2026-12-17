export const $ = (selector, root = document) => root.querySelector(selector);
export const escape = value => String(value ?? '').replace(/[&<>"']/g, char => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[char]));
export const id = value => encodeURIComponent(value);
export const money = (value, currency) => {
    if (value == null) return '—';
    try {
        return new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(value);
    } catch {
        return String(value) + (currency ? ' ' + currency : '');
    }
};
export const date = value => value ? new Date(value).toLocaleString() : '—';
export const hasRole = (user, role) => (user?.roles || []).some(item => String(item).toUpperCase().replace(/^ROLE_/, '') === role);
export const formValues = form => Object.fromEntries(new FormData(form));
export const empty = message => '<div class="empty">' + escape(message) + '</div>';
export const loading = '<div class="empty" role="status">Loading…</div>';
export const options = (values, placeholder) =>
    (placeholder ? '<option value="">' + escape(placeholder) + '</option>' : '') +
    values.map(value => '<option value="' + escape(Array.isArray(value) ? value[0] : value) + '">' +
        escape(Array.isArray(value) ? value[1] : value) + '</option>').join('');
export const field = (label, name, attributes = '') =>
    '<label class="field">' + escape(label) + '<input name="' + escape(name) + '" ' + attributes + '></label>';
export const select = (label, name, values, placeholder) =>
    '<label class="field">' + escape(label) + '<select name="' + name + '">' + options(values, placeholder) + '</select></label>';
export function imageUrl(value) {
    if (!value) return '';
    try {
        const url = new URL(value, location.origin);
        return ['http:', 'https:'].includes(url.protocol) ? url.href : '';
    } catch {
        return '';
    }
}
export function photo(url, css = '') {
    const safe = imageUrl(url);
    return safe ? '<img class="' + css + '" src="' + escape(safe) + '" alt="Property photo" loading="lazy">' :
        '<div class="photo-empty ' + css + '">No photo</div>';
}
export function showError(element, error) {
    if (!element || error.name === 'AbortError') return;
    const details = error.fields ? Object.entries(error.fields).map(([key, value]) => key + ': ' + value).join('; ') : '';
    element.className = 'error';
    element.textContent = [error.message, details, error.retry && 'Retry after: ' + error.retry,
        error.trace && 'Trace: ' + error.trace].filter(Boolean).join(' · ');
}
export function status(element, message = '') {
    element.className = message ? 'notice' : '';
    element.textContent = message;
}
export async function busy(button, action, errorElement) {
    if (button.disabled) return;
    button.disabled = true;
    try {
        await action();
    } catch (error) {
        showError(errorElement, error);
    } finally {
        button.disabled = false;
    }
}
export const countries = [['US', 'United States'], ['GB', 'United Kingdom'], ['FR', 'France']];
export const currencies = ['USD', 'EUR', 'GBP'];
export const types = [['house', 'House'], ['apartment', 'Apartment']];
export function getCompare() {
    try {
        return JSON.parse(sessionStorage.getItem('ee.compare') || '[]');
    } catch {
        return [];
    }
}
export function toggleCompare(propertyId) {
    const ids = getCompare();
    const index = ids.indexOf(String(propertyId));
    if (index >= 0) ids.splice(index, 1);
    else {
        if (ids.length >= 4) throw new Error('Compare up to four properties.');
        ids.push(String(propertyId));
    }
    sessionStorage.setItem('ee.compare', JSON.stringify(ids));
    return ids.includes(String(propertyId));
}
export function compareButton(propertyId) {
    return '<button type="button" class="secondary" data-compare="' + escape(propertyId) + '">' +
        (getCompare().includes(String(propertyId)) ? 'Remove comparison' : 'Compare') + '</button>';
}
export function bindCompare(root, errorElement) {
    root.addEventListener('click', event => {
        const button = event.target.closest('[data-compare]');
        if (!button) return;
        try {
            button.textContent = toggleCompare(button.dataset.compare) ? 'Remove comparison' : 'Compare';
        } catch (error) {
            showError(errorElement, error);
        }
    });
}
