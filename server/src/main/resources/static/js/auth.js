import { api, session } from './api.js';
import { $, escape, field, select, formValues, busy, showError } from './ui.js';

export function renderAuth(ctx, register = false) {
    ctx.root.innerHTML = `<section class="panel auth"><h1>${register ? 'Create account' : 'Sign in'}</h1>
        <form id="auth-form" class="form">
            ${register ? field('First name', 'firstName', 'required maxlength="100"') + field('Last name', 'lastName', 'required maxlength="100"') : ''}
            ${field('Email', 'email', 'type="email" required maxlength="255" autocomplete="email"')}
            ${field('Password', 'password', 'type="password" required autocomplete="' + (register ? 'new-password" minlength="8" maxlength="72"' : 'current-password"') + '')}
            ${register ? select('Account type', 'role', [['buyer', 'Buyer'], ['owner', 'Owner']]) : ''}
            <button>${register ? 'Register' : 'Sign in'}</button>
            <div id="auth-error" role="alert"></div>
        </form>
        <p class="space"><a href="#${register ? 'login' : 'register'}">${register ? 'Already registered? Sign in' : 'New here? Create account'}</a></p></section>`;
    const form = $('#auth-form');
    form.onsubmit = event => {
        event.preventDefault();
        busy(form.querySelector('button'), async () => {
            const result = await api('/auth/' + (register ? 'register' : 'login'), { method: 'POST', auth: false, body: formValues(form) });
            if (!ctx.active()) return;
            session.save(result);
            ctx.setUser(result.user);
            location.hash = '#catalog';
        }, $('#auth-error'));
    };
}
export function renderProfile(ctx) {
    const user = ctx.user;
    ctx.root.innerHTML = `<section class="panel wide"><h1>Account</h1>
        <dl><dt>Name</dt><dd>${escape(user.firstName)} ${escape(user.lastName)}</dd><dt>Email</dt><dd>${escape(user.email)}</dd>
        <dt>Roles</dt><dd>${escape((user.roles || []).join(', '))}</dd></dl>
        <button id="logout" class="secondary">Sign out</button><div id="logout-error" role="alert"></div></section>`;
    $('#logout').onclick = () => busy($('#logout'), async () => {
        await api('/auth/logout', { method: 'POST' });
        session.clear();
        ctx.setUser(null);
        location.hash = '#catalog';
    }, $('#logout-error'));
}
