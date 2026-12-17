import { api, query } from './api.js';
import { askConfirm, toast, filePickerMarkup, mountFilePicker } from './components.js';
import { $, escape, id, date, money, formValues, busy, empty, loading, showError, status } from './ui.js';

export function renderAdmin(ctx) {
    ctx.root.innerHTML = `
        <h1>Administration</h1>
        <div class="tabs"><button data-tab="users">Users</button><button class="secondary" data-tab="properties">Listings</button><button class="secondary" data-tab="hud">HUD data import</button></div>
        <section class="panel" id="admin-content"></section>`;
    const content = $('#admin-content');
    let version = 0;
    let disposeTab = () => {};
    ctx.onCleanup(() => disposeTab());
    function open(tab) {
        disposeTab();
        disposeTab = () => {};
        const current = ++version;
        for (const button of ctx.root.querySelectorAll('[data-tab]')) button.classList.toggle('secondary', button.dataset.tab !== tab);
        if (tab === 'hud') {
            content.innerHTML = '<h2>Import HUD data</h2><form id="hud-form" class="form">' +
                filePickerMarkup('csv') + '<button type="submit">Import</button></form><div id="hud-status" role="status"></div>';
            const form = $('#hud-form');
            const picker = mountFilePicker(form, 'csv');
            disposeTab = () => picker.dispose();
            form.onsubmit = async event => {
                event.preventDefault();
                const button = form.querySelector('button[type=submit]');
                if (button.disabled) return;
                const body = picker.payload();
                if (!body) return;
                const accepted = await askConfirm({
                    title: 'Import HUD data?',
                    message: 'Matching ZIP codes, bedroom counts and fiscal years will be inserted or updated.',
                    confirmLabel: 'Import', signal: ctx.signal
                });
                if (!accepted || !ctx.active() || version !== current) return;
                const feedback = $('#hud-status');
                busy(button, async () => {
                    picker.setBusy(true);
                    try {
                        const result = await api('/admin/hud/import', { method: 'POST', body });
                        if (!ctx.active() || version !== current) return;
                        status(feedback, 'Imported: ' + result.processed + ' processed, ' + result.inserted + ' inserted, ' + result.updated + ' updated. Years: ' + result.fiscalYears + '.');
                        form.reset();
                        toast('HUD data imported successfully.');
                    } finally {
                        if (ctx.active() && version === current) picker.setBusy(false);
                    }
                }, feedback);
            };
            return;
        }
        const users = tab === 'users';
        content.innerHTML = `<form id="admin-search" class="actions"><label class="field grow">Search<input name="q" placeholder="${users ? 'Email or name' : 'Title or address'}"></label>
            ${users ? '' : '<label class="field">Status<select name="status"><option value="">All statuses</option><option value="draft">Draft</option><option value="published">Published</option><option value="archived">Archived</option></select></label>'}
            <button>Search</button></form><div id="admin-error" role="alert"></div><div id="admin-table" class="table-wrap">${loading}</div>`;
        const form = $('#admin-search');
        const table = $('#admin-table');
        const error = $('#admin-error');
        let request = 0;
        async function load() {
            const seq = ++request;
            try {
                const rows = await api('/admin/' + tab + query(formValues(form)), { signal: ctx.signal });
                if (!ctx.active() || version !== current || seq !== request) return;
                error.textContent = '';
                error.className = '';
                const header = users ? ['User', 'Roles', 'Status', 'Created', 'Action'] : ['Listing', 'Owner', 'Price', 'Status', 'Action'];
                table.innerHTML = rows.length ? '<table><thead><tr>' + header.map(cell => '<th>' + cell + '</th>').join('') +
                    '</tr></thead><tbody>' + rows.map(row => {
                        const action = users ? (String(row.id) === String(ctx.user.id) ? null : row.blocked ? 'unblock' : 'block') : String(row.status).toLowerCase() === 'published' ? 'unpublish' : null;
                        const cells = users ? [row.firstName + ' ' + row.lastName + ' · ' + row.email, (row.roles || []).join(', '), row.blocked ? 'Blocked' : 'Active', date(row.createdAt)] :
                            [row.title, row.ownerEmail, money(row.price, row.currency), row.status];
                        return '<tr>' + cells.map(cell => '<td>' + escape(cell) + '</td>').join('') + '<td>' +
                            (action ? '<button class="secondary" data-row="' + escape(row.id) + '" data-action="' + action + '">' + action.charAt(0).toUpperCase() + action.slice(1) + '</button>' : '—') + '</td></tr>';
                    }).join('') + '</tbody></table>' : empty('No matching records.');
            } catch (err) {
                if (ctx.active() && version === current && seq === request) {
                    showError(error, err);
                    table.innerHTML = empty('Unable to load records.');
                }
            }
        }
        form.onsubmit = event => { event.preventDefault(); load(); };
        table.onclick = async event => {
            const button = event.target.closest('[data-row]');
            if (!button || button.disabled) return;
            const action = button.dataset.action;
            const labels = {
                block: ['Block user?', 'This user will lose access until unblocked.', 'Block'],
                unblock: ['Unblock user?', 'This user will regain access.', 'Unblock'],
                unpublish: ['Unpublish listing?', 'The listing will no longer be visible in the public catalog.', 'Unpublish']
            };
            const [title, message, confirmLabel] = labels[action];
            if (!await askConfirm({ title, message, confirmLabel, danger: action !== 'unblock', signal: ctx.signal }) ||
                !ctx.active() || version !== current) return;
            busy(button, async () => {
                await api('/admin/' + tab + '/' + id(button.dataset.row) + '/' + button.dataset.action, { method: 'POST' });
                if (ctx.active() && version === current) {
                    toast(action === 'block' ? 'User blocked.' : action === 'unblock' ? 'User unblocked.' : 'Listing unpublished.');
                    await load();
                }
            }, error);
        };
        load();
    }
    ctx.root.querySelector('.tabs').onclick = event => {
        const button = event.target.closest('[data-tab]');
        if (button) open(button.dataset.tab);
    };
    open('users');
}
