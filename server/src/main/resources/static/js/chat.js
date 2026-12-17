import { api, session, query } from './api.js';
import { $, escape, id, photo, date, loading, empty, busy, showError } from './ui.js';

export async function renderChat(ctx, chatId) {
    ctx.root.innerHTML = `
        <div class="section-head"><h1>Messages</h1><small id="connection">Connecting…</small></div>
        <div id="chat-error" role="alert"></div>
        <div class="chat-layout">
            <aside class="panel chat-list" id="chat-list">${loading}</aside>
            <section class="panel chat-panel">
                <h2 id="chat-title">Select a conversation</h2>
                <button class="secondary" type="button" id="older" hidden>Load earlier messages</button>
                <div id="messages" class="message-list" role="log" aria-live="polite">${chatId ? loading : empty('Select a conversation to start.')}</div>
                <form id="send" class="actions" hidden><label class="field grow">Message<input name="text" required maxlength="5000" autocomplete="off"></label><button>Send</button></form>
            </section>
        </div>`;
    const list = $('#chat-list');
    const messages = $('#messages');
    const error = $('#chat-error');
    const form = $('#send');
    let page = 0;
    let last = true;
    let refreshing = false;
    let rerun = false;
    let client;
    let currentChat;
    const cache = new Map();
    function drawMessages(scroll = false) {
        const entries = [...cache.values()].sort((a, b) => String(a.createdAt).localeCompare(String(b.createdAt)));
        messages.innerHTML = entries.length ? entries.map(item => {
            const own = String(item.senderId) === String(ctx.user.id);
            return '<article class="bubble ' + (own ? 'own' : '') + '"><p>' + escape(item.text) + '</p><small>' +
                escape(date(item.createdAt)) + (own && item.isRead ? ' · Read' : '') + '</small></article>';
        }).join('') : empty('No messages yet.');
        if (scroll) messages.scrollTop = messages.scrollHeight;
    }
    async function refresh() {
        if (!ctx.active()) return;
        if (refreshing) { rerun = true; return; }
        refreshing = true;
        try {
            const chats = await api('/chats', { signal: ctx.signal });
            if (!ctx.active()) return;
            list.innerHTML = chats.length ? chats.map(chat =>
                '<a class="chat-link ' + (String(chat.id) === chatId ? 'selected' : '') + '" href="#messages/' + id(chat.id) + '">' +
                photo(chat.propertyPhotoUrl, 'chat-photo') + '<div><strong>' + escape(chat.propertyTitle) + '</strong><small>' +
                escape(chat.lastMessage?.text || 'No messages') + '</small></div>' +
                (chat.unreadCount ? '<span class="tag">' + escape(chat.unreadCount) + '</span>' : '') + '</a>').join('') : empty('No conversations yet.');
            if (!chatId) return;
            if (!currentChat) {
                currentChat = await api('/chats/' + id(chatId), { signal: ctx.signal });
                if (!ctx.active()) return;
                $('#chat-title').textContent = currentChat.propertyTitle || 'Conversation';
                form.hidden = false;
            }
            const result = await api('/chats/' + id(chatId) + '/messages' + query({ page: 0, size: 50 }), { signal: ctx.signal });
            if (!ctx.active()) return;
            const atBottom = !cache.size || messages.scrollHeight - messages.scrollTop - messages.clientHeight < 100;
            const before = messages.scrollTop;
            result.content.forEach(item => cache.set(item.id, item));
            if (page === 0) last = result.last;
            $('#older').hidden = last;
            drawMessages(atBottom);
            if (!atBottom) messages.scrollTop = before;
            if (result.content.some(item => !item.isRead && String(item.senderId) !== String(ctx.user.id))) {
                await api('/chats/' + id(chatId) + '/read', { method: 'POST', signal: ctx.signal });
            }
            error.textContent = '';
            error.className = '';
        } catch (err) {
            if (ctx.active()) showError(error, err);
        } finally {
            refreshing = false;
            if (rerun && ctx.active()) { rerun = false; refresh(); }
        }
    }
    $('#older').onclick = () => busy($('#older'), async () => {
        const next = page + 1;
        const result = await api('/chats/' + id(chatId) + '/messages' + query({ page: next, size: 50 }), { signal: ctx.signal });
        if (!ctx.active()) return;
        const height = messages.scrollHeight;
        const top = messages.scrollTop;
        page = next;
        last = result.last;
        result.content.forEach(item => cache.set(item.id, item));
        drawMessages();
        messages.scrollTop = top + messages.scrollHeight - height;
        $('#older').hidden = last;
    }, error);
    form.onsubmit = event => {
        event.preventDefault();
        const text = form.elements.text.value.trim();
        if (!text) return;
        busy(form.querySelector('button'), async () => {
            const message = await api('/chats/' + id(chatId) + '/messages', { method: 'POST', body: { text } });
            if (!ctx.active()) return;
            if (form.elements.text.value.trim() === text) form.reset();
            cache.set(message.id, message);
            drawMessages(true);
            refresh();
        }, error);
    };
    const timer = setInterval(refresh, 8000);
    ctx.onCleanup(() => {
        clearInterval(timer);
        client?.deactivate();
    });
    refresh();
    // STOMP follows the backend's docs/websocket.md. REST remains usable if CDN or socket is unavailable.
    try {
        const { Client } = await import('https://cdn.jsdelivr.net/npm/@stomp/stompjs@7/+esm');
        if (!ctx.active()) return;
        client = new Client({
            brokerURL: (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host + '/ws/chat',
            connectHeaders: { Authorization: 'Bearer ' + session.token },
            reconnectDelay: 3000,
            connectionTimeout: 8000
        });
        client.onConnect = () => {
            if (!ctx.active()) return;
            $('#connection').textContent = 'Live updates';
            if (chatId) client.subscribe('/topic/chats/' + chatId, refresh);
            client.subscribe('/user/queue/chat-notifications', refresh);
            refresh();
        };
        client.onWebSocketClose = client.onStompError = () => {
            if (ctx.active()) $('#connection').textContent = 'REST updates · reconnecting';
        };
        client.activate();
    } catch {
        if (ctx.active()) $('#connection').textContent = 'REST updates every 8 seconds';
    }
}
