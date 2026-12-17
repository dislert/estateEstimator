import { api, query } from './api.js';
import { $, escape, id, money, date, photo, field, select, formValues, countries, currencies, types, loading, empty, busy, status, showError } from './ui.js';
import { askConfirm, toast, filePickerMarkup, mountFilePicker } from './components.js';
import { mapView } from './map.js';

export async function renderListings(ctx) {
    ctx.root.innerHTML = '<div class="section-head"><h1>My listings</h1><a class="btn" href="#create">Create listing</a></div><div id="mine">' + loading + '</div>';
    const items = await api('/properties/mine', { signal: ctx.signal });
    if (!ctx.active()) return;
    $('#mine').innerHTML = items.length ? '<div class="listing-grid">' + items.map(p => `
        <article class="panel">${photo(p.photoUrl, 'compare-photo')}
            <div class="section-head"><h2>${escape(p.title)}</h2><span class="tag">${escape(p.status)}</span></div>
            <strong>${escape(money(p.price, p.currency))}</strong><p class="muted">${escape(date(p.updatedAt))}</p>
            <div class="actions"><a class="btn" href="#edit/${id(p.id)}">Edit</a>
            ${String(p.status).toLowerCase() === 'published' ? '<a class="btn secondary" href="#property/' + id(p.id) + '">View listing</a>' : ''}</div>
        </article>`).join('') + '</div>' : empty('You have no listings yet.');
}

export async function renderEditor(ctx, propertyId) {
    ctx.root.innerHTML = loading;
    let property = propertyId ? await api('/properties/' + id(propertyId), { signal: ctx.signal }) : null;
    if (!ctx.active()) return;
    let locationMeta = property?.location || {};
    let dirty = false;
    let pending = false;
    let revision = 0;
    let geoRequest = 0;
    ctx.root.innerHTML = `
        <div class="section-head"><div><a href="#listings" class="muted">← My listings</a><h1>${property ? 'Edit listing' : 'Create listing'}</h1></div><span class="tag" id="listing-status"></span></div>
        <form class="form panel" id="editor">
            <h2>Property details</h2>
            ${field('Title', 'title', 'required maxlength="255"')}
            <label class="field">Description<textarea name="description" rows="5" maxlength="10000"></textarea></label>
            <div class="filter-grid">
                ${field('Price', 'price', 'required type="number" step="0.01" min="0.01" max="9999999999999.99"')}
                ${select('Currency', 'currency', currencies)}
                ${select('Property type', 'propertyType', types)}
                ${field('Area (m²)', 'area', 'required type="number" step="0.01" min="0.01" max="999999.99"')}
                ${field('Rooms', 'rooms', 'required type="number" min="1"')}
                ${field('Bedrooms', 'bedrooms', 'required type="number" min="1" max="4"')}
            </div>
            <h2>Address and location</h2>
            <div class="actions"><label class="field grow">Find address<input id="address-search" placeholder="Street, city, postal code"></label><button type="button" id="find-address" class="secondary">Find address</button></div>
            <div id="address-results"></div>
            <div id="geo-status" role="status"></div>
            <div class="split">
                <div class="form">
                    ${select('Country', 'country', countries)}
                    <div class="cols">${field('ZIP / postal code', 'zipCode', 'required maxlength="20"')}${field('Region', 'region', 'maxlength="100"')}</div>
                    ${field('City', 'city', 'required maxlength="100"')}
                    <div class="cols">${field('Street', 'street', 'maxlength="255"')}${field('House number', 'houseNumber', 'maxlength="20"')}</div>
                    <div class="cols">${field('Latitude', 'latitude', 'required type="number" min="-90" max="90" step="any"')}${field('Longitude', 'longitude', 'required type="number" min="-180" max="180" step="any"')}</div>
                    <small>Click the map or enter coordinates manually.</small>
                </div>
                <div class="map" id="editor-map"></div>
            </div>
            <div id="save-status" role="status"></div><div class="actions"><button id="save">Save listing</button><button type="button" id="publish" class="secondary">Publish</button></div>
        </form>
        <section class="panel space"><h2>Property photos</h2><div id="photos"></div>
            <form id="upload-form" class="form">${filePickerMarkup('image')}<button type="submit">Upload photo</button></form>
            <div id="photo-status" role="status"></div>
        </section>`;
    const form = $('#editor');
    const uploadForm = $('#upload-form');
    const picker = mountFilePicker(uploadForm, 'image');
    ctx.onCleanup(() => picker.dispose());
    const saveStatus = $('#save-status');
    const geoStatus = $('#geo-status');
    const addressResults = $('#address-results');
    const set = (key, value) => { if (form.elements[key]) form.elements[key].value = value ?? ''; };
    const coords = () => ({ latitude: form.elements.latitude.value, longitude: form.elements.longitude.value });
    const map = mapView('editor-map', ctx, async (lat, lon) => {
        markDirty();
        locationMeta = { manuallyEntered: true, geocodingSource: 'manual' };
        set('latitude', lat.toFixed(8));
        set('longitude', (((lon + 180) % 360 + 360) % 360 - 180).toFixed(8));
        map.show([coords()], false);
        const sequence = ++geoRequest;
        status(geoStatus, 'Looking up address…');
        try {
            const result = await api('/geo/reverse' + query({ lat: coords().latitude, lon: coords().longitude, lang: 'en' }), { signal: ctx.signal });
            if (!ctx.active() || sequence !== geoRequest) return;
            if (result) applyAddress(result, false);
            else status(geoStatus, 'No address found. Fill in the address manually.');
        } catch (error) {
            if (ctx.active() && sequence === geoRequest) showError(geoStatus, error);
        }
    });
    function markDirty() {
        dirty = true;
        revision++;
    }
    function applyAddress(result, move = true) {
        const country = String(result.countryCode || result.country || '').toUpperCase();
        if (!countries.some(item => item[0] === country)) {
            status(geoStatus, 'This country is not supported. Choose US, GB or FR.');
            return;
        }
        for (const key of ['zipCode', 'region', 'city', 'street', 'houseNumber']) set(key, result[key]);
        set('country', country);
        if (move) {
            set('latitude', Number(result.latitude).toFixed(8));
            set('longitude', Number(result.longitude).toFixed(8));
        }
        locationMeta = { manuallyEntered: false, geocodingSource: 'photon', normalizedAddress: result.normalizedAddress || result.label, district: result.district };
        map.show([coords()], move);
        markDirty();
        status(geoStatus, 'Address selected. Check postal code and other details.');
        addressResults.replaceChildren();
    }
    if (property) {
        for (const [key, value] of Object.entries(property)) set(key, value);
        for (const [key, value] of Object.entries(property.location)) set(key, value);
        map.show([coords()]);
    }
    form.oninput = event => {
        if (!event.target.name) return;
        markDirty();
        if (['latitude', 'longitude', 'city', 'zipCode', 'country', 'region', 'street', 'houseNumber'].includes(event.target.name)) {
            geoRequest++;
            locationMeta = { manuallyEntered: true, geocodingSource: 'manual' };
            if (['latitude', 'longitude'].includes(event.target.name)) map.show([coords()], false);
        }
    };
    async function findAddress() {
        const q = $('#address-search').value.trim();
        if (q.length < 3) return status(geoStatus, 'Enter at least three characters.');
        const sequence = ++geoRequest;
        status(geoStatus, 'Searching…');
        addressResults.replaceChildren();
        const results = await api('/geo/search' + query({ q, limit: 5, lang: 'en' }), { signal: ctx.signal });
        if (!ctx.active() || sequence !== geoRequest) return;
        status(geoStatus, results.length ? '' : 'No matching addresses. Enter the address manually.');
        results.forEach(result => {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'secondary address-option';
            button.textContent = result.label || result.normalizedAddress;
            button.onclick = () => { geoRequest++; applyAddress(result); };
            addressResults.append(button);
        });
    }
    $('#find-address').onclick = () => busy($('#find-address'), findAddress, geoStatus);
    $('#address-search').onkeydown = event => {
        if (event.key === 'Enter') { event.preventDefault(); $('#find-address').click(); }
    };
    function payload() {
        const data = formValues(form);
        return {
            title: data.title.trim(), description: data.description, price: Number(data.price), currency: data.currency,
            propertyType: data.propertyType, area: Number(data.area), rooms: Number(data.rooms), bedrooms: Number(data.bedrooms),
            location: {
                zipCode: data.zipCode.trim(), country: data.country, region: data.region, city: data.city.trim(),
                street: data.street, houseNumber: data.houseNumber,
                latitude: Number(Number(data.latitude).toFixed(8)), longitude: Number(Number(data.longitude).toFixed(8)),
                manuallyEntered: locationMeta.manuallyEntered ?? true, geocodingSource: locationMeta.geocodingSource || 'manual',
                normalizedAddress: locationMeta.normalizedAddress || null, district: locationMeta.district || null
            }
        };
    }
    function refreshPhotos() {
        $('#listing-status').textContent = property?.status || 'Not saved';
        $('#publish').textContent = String(property?.status).toLowerCase() === 'published' ? 'Unpublish' : 'Publish';
        $('#upload-form button[type=submit]').disabled = !property || pending;
        picker.setLocked(!property || pending);
        $('#photos').innerHTML = property?.photos?.length ? '<div class="photo-grid">' + property.photos.map(item =>
            '<div>' + photo(item.url, 'compare-photo') + '<button type="button" class="secondary" data-remove="' + escape(item.id) + '">Remove</button></div>').join('') +
            '</div>' : empty(property ? 'No photos uploaded.' : 'Save your listing before uploading photos.');
    }
    async function save(auto = false) {
        if (!form.checkValidity() || !form.elements.title.value.trim() || !form.elements.zipCode.value.trim() || !form.elements.city.value.trim()) {
            if (!auto) {
                form.reportValidity();
                status(saveStatus, 'Complete the required fields before saving.');
            }
            return false;
        }
        const sequence = revision;
        const data = payload();
        property = await api('/properties' + (property ? '/' + id(property.id) : ''), { method: property ? 'PUT' : 'POST', body: data });
        if (!ctx.active()) return false;
        dirty = sequence !== revision;
        ctx.replaceHash('#edit/' + id(property.id));
        status(saveStatus, dirty ? 'Saved. New changes pending.' : 'Saved at ' + new Date().toLocaleTimeString());
        refreshPhotos();
        if (!auto) toast('Listing saved.');
        return true;
    }
    async function execute(action, element = saveStatus) {
        if (pending) return;
        pending = true;
        const controls = [$('#save'), $('#publish'), $('#upload-form button[type=submit]')];
        controls.forEach(button => button.disabled = true);
        picker.setLocked(true);
        try {
            await action();
        } catch (error) {
            if (ctx.active()) showError(element, error);
        } finally {
            pending = false;
            if (ctx.active()) {
                controls.forEach(button => button.disabled = false);
                $('#upload-form button[type=submit]').disabled = !property;
                picker.setLocked(!property);
            }
        }
    }
    form.onsubmit = event => { event.preventDefault(); execute(() => save()); };
    $('#publish').onclick = () => execute(async () => {
        const published = String(property?.status).toLowerCase() === 'published';
        if (!await askConfirm({
            title: published ? 'Unpublish listing?' : 'Publish listing?',
            message: published ? 'The property will no longer appear in the public catalog.' : 'The property will be visible to buyers in the public catalog.',
            confirmLabel: published ? 'Unpublish' : 'Publish',
            danger: published, signal: ctx.signal
        })) return;
        if (!published && (!property || dirty) && !await save()) return;
        property = await api('/properties/' + id(property.id) + (published ? '/unpublish' : '/publish'), { method: 'POST' });
        if (!ctx.active()) return;
        refreshPhotos();
        status(saveStatus, published ? 'Listing unpublished.' : 'Listing published.');
        toast(published ? 'Listing unpublished.' : 'Listing published.');
    });
    $('#upload-form').onsubmit = event => {
        event.preventDefault();
        if (!property || pending) return;
        const upload = event.currentTarget;
        const body = picker.payload();
        if (!body) return;
        execute(async () => {
            picker.setBusy(true);
            try {
                const item = await api('/properties/' + id(property.id) + '/photos', { method: 'POST', body });
                if (!ctx.active()) return;
                property.photos = [...(property.photos || []), item];
                upload.reset();
                refreshPhotos();
                status($('#photo-status'), 'Photo uploaded.');
                toast('Photo uploaded.');
            } finally {
                if (ctx.active()) picker.setBusy(false);
            }
        }, $('#photo-status'));
    };
    $('#photos').onclick = async event => {
        const button = event.target.closest('[data-remove]');
        if (!button || pending || !await askConfirm({
            title: 'Remove photo?', message: 'This photo will be removed from the listing.',
            confirmLabel: 'Remove', danger: true, signal: ctx.signal
        }) || !ctx.active()) return;
        execute(async () => {
            await api('/properties/' + id(property.id) + '/photos/' + id(button.dataset.remove), { method: 'DELETE' });
            if (!ctx.active()) return;
            property.photos = property.photos.filter(item => String(item.id) !== button.dataset.remove);
            refreshPhotos();
            toast('Photo removed.');
        }, $('#photo-status'));
    };
    const timer = setInterval(() => {
        if (dirty && !pending && String(property?.status || 'draft').toLowerCase() === 'draft' && form.checkValidity()) execute(() => save(true));
    }, 30000);
    const beforeUnload = event => {
        if (dirty || pending) { event.preventDefault(); event.returnValue = ''; }
    };
    window.addEventListener('beforeunload', beforeUnload);
    ctx.onCleanup(() => {
        clearInterval(timer);
        window.removeEventListener('beforeunload', beforeUnload);
    });
    let leaveConfirmation = null;
    ctx.canLeave = () => {
        if (!dirty && !pending) return true;
        if (!leaveConfirmation) {
            leaveConfirmation = askConfirm({
                title: 'Leave this page?', message: 'Unsaved edits may be lost. An ongoing request may still complete.',
                confirmLabel: 'Leave page', danger: true, signal: ctx.signal
            }).finally(() => { leaveConfirmation = null; });
        }
        return leaveConfirmation;
    };
    refreshPhotos();
}
