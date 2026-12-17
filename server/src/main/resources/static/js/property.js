import { api } from './api.js';
import { toast } from './components.js';
import { $, escape, money, photo, id, hasRole, busy, showError, loading, empty, compareButton, bindCompare, getCompare, toggleCompare } from './ui.js';
import { mapView } from './map.js';
import { renderAnalytics, fetchAnalytics, metricValues } from './analytics.js';

export async function renderProperty(ctx, propertyId) {
    ctx.root.innerHTML = loading;
    const property = await api('/properties/' + id(propertyId) + '/public', { auth: false, signal: ctx.signal });
    if (!ctx.active()) return;
    const location = property.location;
    const address = location.normalizedAddress || [location.street, location.houseNumber, location.city, location.region, location.zipCode, location.country].filter(Boolean).join(', ');
    ctx.root.innerHTML = `
        <a class="muted" href="#catalog">← Back to catalog</a>
        <div class="section-head"><div><h1>${escape(property.title)}</h1><p class="muted">${escape(address)}</p></div>${compareButton(property.id)}</div>
        <div id="property-error" role="alert"></div>
        <div class="split property-layout">
            <section class="panel gallery">
                <div id="hero-photo">${photo(property.photos?.[0]?.url, 'hero-photo')}</div>
                <div class="thumbnails">${(property.photos || []).map((item, index) =>
                    '<button type="button" class="secondary" data-photo="' + index + '" aria-label="View photo ' + (index + 1) + '">' + photo(item.url) + '</button>').join('')}</div>
            </section>
            <section class="panel">
                <div class="price large">${escape(money(property.price, property.currency))}</div>
                <div class="metrics space"><div class="metric"><small>Area</small><strong>${escape(property.area)} m²</strong></div>
                <div class="metric"><small>Rooms</small><strong>${escape(property.rooms)}</strong></div>
                <div class="metric"><small>Bedrooms</small><strong>${escape(property.bedrooms)}</strong></div></div>
                <h2>About this property</h2><p class="preserve">${escape(property.description || 'No description provided.')}</p>
                ${hasRole(ctx.user, 'BUYER') && String(ctx.user.id) !== String(property.ownerId) ?
                    '<form id="request-form" class="form"><label class="field">Message to owner<textarea name="message" required maxlength="5000" rows="3"></textarea></label><button>Send enquiry</button></form>' :
                    !ctx.user ? '<a href="#login" class="btn">Sign in to contact the owner</a>' : ''}
                <div id="request-status" role="status"></div>
            </section>
        </div>
        <section class="panel space"><h2>Investment analytics</h2><div id="analytics">${loading}</div></section>
        <section class="panel space"><h2>Location</h2><div id="property-map" class="map"></div></section>`;
    bindCompare($('.section-head'), $('#property-error'));
    $('.thumbnails').onclick = event => {
        const button = event.target.closest('[data-photo]');
        if (button) $('#hero-photo').innerHTML = photo(property.photos[Number(button.dataset.photo)].url, 'hero-photo');
    };
    const form = $('#request-form');
    if (form) form.onsubmit = event => {
        event.preventDefault();
        busy(form.querySelector('button'), async () => {
            const result = await api('/applications', {
                method: 'POST', body: { propertyId: property.id, message: form.elements.message.value.trim() }
            });
            if (ctx.active()) {
                toast('Enquiry sent.');
                locationHash(result.chatId ? '#messages/' + id(result.chatId) : '#requests');
            }
        }, $('#request-status'));
    };
    mapView('property-map', ctx).show([location]);
    await renderAnalytics($('#analytics'), property, ctx);
}
function locationHash(value) {
    window.location.hash = value;
}
export async function renderCompare(ctx) {
    const ids = getCompare();
    ctx.root.innerHTML = '<h1>Compare properties</h1><p class="muted">Compare up to four listings. Prices are displayed in their original currencies.</p><div id="compare-items">' + loading + '</div>';
    if (!ids.length) {
        $('#compare-items').innerHTML = empty('Add properties from the catalog to compare.') + '<a href="#catalog" class="btn">Explore catalog</a>';
        return;
    }
    const items = await Promise.allSettled(ids.map(async propertyId => {
        const property = await api('/properties/' + id(propertyId) + '/public', { auth: false, signal: ctx.signal });
        const analytics = await fetchAnalytics(property, ctx.signal);
        return { property, analytics };
    }));
    if (!ctx.active()) return;
    $('#compare-items').innerHTML = '<div class="compare-grid">' + items.map((item, index) => {
        if (item.status === 'rejected') return '<section class="panel"><p>' + escape(item.reason.message) + '</p>' + compareButton(ids[index]) + '</section>';
        const { property: p, analytics } = item.value;
        const [rent, gross] = analytics.map(result => result.status === 'fulfilled' ? result.value : null);
        const metrics = metricValues(rent, gross);
        return '<section class="panel">' + photo(p.photos?.[0]?.url, 'compare-photo') +
            '<h2><a href="#property/' + id(p.id) + '">' + escape(p.title) + '</a></h2>' +
            '<dl><dt>Price</dt><dd>' + escape(money(p.price, p.currency)) + '</dd><dt>Area</dt><dd>' + escape(p.area) +
            ' m²</dd><dt>Bedrooms</dt><dd>' + escape(p.bedrooms) + '</dd><dt>Rent estimate</dt><dd>' + escape(metrics.rent) +
            '</dd><dt>Gross yield</dt><dd>' + escape(metrics.yield) + '</dd></dl>' + compareButton(p.id) + '</section>';
    }).join('') + '</div>';
    $('#compare-items').onclick = event => {
        const button = event.target.closest('[data-compare]');
        if (button) {
            toggleCompare(button.dataset.compare);
            ctx.refresh();
        }
    };
}
