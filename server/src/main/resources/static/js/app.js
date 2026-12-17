import { api, session } from './api.js';
import { $, escape, hasRole, loading, showError } from './ui.js';
import { renderAuth, renderProfile } from './auth.js';
import { renderCatalog } from './catalog.js';
import { renderProperty, renderCompare } from './property.js';
import { renderListings, renderEditor } from './listings.js';
import { renderRequests } from './applications.js';
import { renderChat } from './chat.js';
import { renderAdmin } from './admin.js';

const root = $('#app');
let user = null;
let context = null;
let currentHash = '';
let routeVersion = 0;
function navigation() {
    const links = [['catalog', 'Explore'], ['compare', 'Compare']];
    if (hasRole(user, 'BUYER') || hasRole(user, 'OWNER')) links.push(['requests', 'Enquiries'], ['messages', 'Messages']);
    if (hasRole(user, 'OWNER')) links.push(['listings', 'My listings']);
    if (hasRole(user, 'ADMIN')) links.push(['admin', 'Admin']);
    $('#nav').innerHTML = links.map(([route, label]) => '<a href="#' + route + '"' +
        (location.hash.split('/')[0] === '#' + route ? ' class="active" aria-current="page"' : '') + '>' + label + '</a>').join('');
    $('.header-actions').innerHTML = user ?
        '<a class="btn secondary" href="#profile">' + escape(user.firstName || 'Account') + '</a>' +
        (hasRole(user, 'OWNER') ? '<a class="btn" href="#create">List property</a>' : '') :
        '<a class="btn secondary" href="#login">Sign in</a><a class="btn" href="#register">Register</a>';
}
function setUser(value) {
    user = value;
    navigation();
}
async function route(force = false) {
    const version = ++routeVersion;
    const previous = context;
    const requestedHash = location.hash || '#catalog';
    if (!force && previous?.canLeave) {
        const allowed = await previous.canLeave();
        if (version !== routeVersion || previous !== context) return;
        if (!allowed) {
            history.replaceState(null, '', currentHash);
            navigation();
            return;
        }
    }
    if (location.hash !== requestedHash) history.replaceState(null, '', requestedHash);
    context?.close();
    const cleanups = [];
    const controller = new AbortController();
    const ctx = {
        root, user, signal: controller.signal, active: () => context === ctx,
        onCleanup: fn => cleanups.push(fn),
        setUser, refresh: () => route(true),
        replaceHash: hash => { history.replaceState(null, '', hash); currentHash = hash; },
        close: () => {
            controller.abort();
            for (const cleanup of cleanups) {
                try { cleanup(); } catch (error) { console.warn(error); }
            }
        }
    };
    context = ctx;
    currentHash = location.hash || '#catalog';
    const [page, parameter] = currentHash.slice(1).split('/');
    navigation();
    root.innerHTML = loading;
    window.scrollTo(0, 0);
    const protectedPages = ['profile', 'listings', 'create', 'edit', 'requests', 'messages', 'admin'];
    const roles = {
        listings: ['OWNER'], create: ['OWNER'], edit: ['OWNER'],
        requests: ['OWNER', 'BUYER'], messages: ['OWNER', 'BUYER'], admin: ['ADMIN']
    };
    if (protectedPages.includes(page) && !user) {
        root.innerHTML = '<section class="panel"><h1>Sign in required</h1><a class="btn" href="#login">Sign in</a></section>';
        return;
    }
    if (roles[page] && !roles[page].some(role => hasRole(user, role))) {
        root.innerHTML = '<section class="panel"><h1>Access denied</h1><p>Your account does not have the required role.</p><a href="#catalog" class="btn">Explore catalog</a></section>';
        return;
    }
    try {
        const key = parameter ? decodeURIComponent(parameter) : null;
        switch (page) {
            case 'catalog': await renderCatalog(ctx); break;
            case 'compare': await renderCompare(ctx); break;
            case 'property': if (!key) throw new Error('Missing property ID.'); await renderProperty(ctx, key); break;
            case 'login': renderAuth(ctx); break;
            case 'register': renderAuth(ctx, true); break;
            case 'profile': renderProfile(ctx); break;
            case 'listings': await renderListings(ctx); break;
            case 'create': await renderEditor(ctx); break;
            case 'edit': if (!key) throw new Error('Missing property ID.'); await renderEditor(ctx, key); break;
            case 'requests': await renderRequests(ctx); break;
            case 'messages': await renderChat(ctx, key); break;
            case 'admin': renderAdmin(ctx); break;
            default: root.innerHTML = '<h1>Page not found</h1><a class="btn" href="#catalog">Explore catalog</a>';
        }
    } catch (error) {
        if (!ctx.active()) return;
        root.innerHTML = '<h1>Something went wrong</h1><div id="route-error" role="alert"></div><div class="actions space"><button id="retry">Try again</button><a class="btn secondary" href="#catalog">Catalog</a></div>';
        showError($('#route-error'), error);
        $('#retry').onclick = () => route(true);
    }
}
window.addEventListener('session-expired', () => {
    setUser(null);
    if (location.hash === '#login') route(true);
    else {
        context?.close();
        context = null;
        location.hash = '#login';
    }
});
window.addEventListener('hashchange', () => route());
async function start() {
    root.innerHTML = loading;
    if (session.token) {
        try {
            setUser(await api('/users/me'));
        } catch (error) {
            if (error.status !== 401) {
                root.innerHTML = '<h1>Unable to restore session</h1><div id="startup-error"></div><button id="startup-retry">Try again</button>';
                showError($('#startup-error'), error);
                $('#startup-retry').onclick = start;
                return;
            }
        }
    }
    await route(true);
}
start();
