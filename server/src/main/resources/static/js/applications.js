import { api, query } from './api.js';
import { askConfirm, toast } from './components.js';
import { $, escape, id, date, money, hasRole, loading, empty, busy, showError } from './ui.js';

export async function renderRequests(ctx) {
    const role = hasRole(ctx.user, 'OWNER') ? 'owner' : 'buyer';
    ctx.root.innerHTML = '<h1>' + (role === 'owner' ? 'Incoming enquiries' : 'My enquiries') + '</h1><div id="request-error" role="alert"></div><div id="requests">' + loading + '</div>';
    const list = $('#requests');
    const error = $('#request-error');
    const labels = { in_progress: 'Mark in progress', closed: 'Close', rejected: 'Reject', cancel: 'Cancel enquiry' };
    async function load() {
        const items = await api('/applications' + query({ role }), { signal: ctx.signal });
        if (!ctx.active()) return;
        list.innerHTML = items.length ? items.map(item => {
            const state = String(item.status).toLowerCase();
            const actions = role === 'owner' ?
                (state === 'new' ? ['in_progress', 'closed', 'rejected'] : state === 'in_progress' ? ['closed', 'rejected'] : []) :
                (['new', 'in_progress'].includes(state) ? ['cancel'] : []);
            return `<article class="panel space"><div class="section-head"><div><h2>${escape(item.propertyTitle)}</h2>
                <span class="muted">${escape(money(item.price, item.currency))} · ${escape(date(item.createdAt))}</span></div>
                <span class="tag">${escape(state.replaceAll('_', ' '))}</span></div>
                <p class="preserve">${escape(item.message)}</p>
                <div class="actions"><a class="btn secondary" href="#property/${id(item.propertyId)}">Property</a>
                ${item.chatId ? '<a class="btn" href="#messages/' + id(item.chatId) + '">Open chat</a>' : ''}
                ${actions.map(action => '<button class="secondary" data-request="' + escape(item.id) + '" data-action="' + action + '">' + escape(labels[action]) + '</button>').join('')}</div>
            </article>`;
        }).join('') : empty('No enquiries yet.');
    }
    list.onclick = async event => {
        const button = event.target.closest('[data-request]');
        if (!button || button.disabled) return;
        const action = button.dataset.action;
        if (!await askConfirm({
            title: labels[action] + '?',
            message: 'The other participant will see the updated enquiry status.',
            confirmLabel: labels[action], danger: action !== 'in_progress', signal: ctx.signal
        }) || !ctx.active()) return;
        busy(button, async () => {
            const path = '/applications/' + id(button.dataset.request);
            if (action === 'cancel') await api(path + '/cancel', { method: 'POST' });
            else await api(path + '/status', { method: 'PATCH', body: { status: action } });
            if (ctx.active()) {
                toast('Enquiry status updated.');
                await load();
            }
        }, error);
    };
    await load();
}
