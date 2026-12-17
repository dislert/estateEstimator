import { api, query } from './api.js';
import { $, escape, money, photo, field, select, formValues, countries, currencies, types, loading, empty, showError, compareButton, bindCompare, id } from './ui.js';
import { mapView } from './map.js';

export function renderCatalog(ctx) {
    ctx.root.innerHTML = `
        <h1>Find your next property</h1>
        <p class="muted">Explore listings and compare investment opportunities.</p>
        <form id="filters" class="panel filter-grid">
            ${select('Country', 'country', countries, 'All countries')}
            ${field('Region', 'region')}
            ${field('City', 'city')}
            ${field('ZIP / postal code', 'zipCode')}
            ${select('Property type', 'propertyType', types, 'All types')}
            ${select('Currency', 'currency', currencies, 'Any currency')}
            ${field('Min price', 'minPrice', 'type="number" min="0" step="0.01"')}
            ${field('Max price', 'maxPrice', 'type="number" min="0" step="0.01"')}
            ${field('Min area (m²)', 'minArea', 'type="number" min="0" step="0.01"')}
            ${field('Max area (m²)', 'maxArea', 'type="number" min="0" step="0.01"')}
            ${field('Min rooms', 'minRooms', 'type="number" min="1"')}
            ${field('Max rooms', 'maxRooms', 'type="number" min="1"')}
            ${field('Min bedrooms', 'minBedrooms', 'type="number" min="1" max="4"')}
            ${field('Max bedrooms', 'maxBedrooms', 'type="number" min="1" max="4"')}
            ${select('Sort by', 'sort', [['created_at_desc','Newest'], ['created_at_asc','Oldest'], ['price_asc','Price ↑'], ['price_desc','Price ↓'], ['area_asc','Area ↑'], ['area_desc','Area ↓'], ['bedrooms_asc','Bedrooms ↑'], ['bedrooms_desc','Bedrooms ↓'], ['distance_asc','Distance ↑']])}
            <div class="actions"><button>Search</button><button type="reset" class="secondary">Reset</button></div>
            <details class="full"><summary>Search within a radius</summary><div class="filter-grid geo-fields">
                ${field('Latitude', 'latitude', 'type="number" min="-90" max="90" step="any"')}
                ${field('Longitude', 'longitude', 'type="number" min="-180" max="180" step="any"')}
                ${field('Radius (km)', 'radiusKm', 'type="number" min="0.1" step="any"')}
                <button type="button" id="map-center" class="secondary">Use map center</button>
            </div></details>
        </form>
        <div id="catalog-error" role="alert"></div>
        <div class="split catalog-layout">
            <section class="panel results"><div class="section-head"><h2>Properties</h2><small id="count"></small></div>
                <div id="list"></div><div class="actions pagination" id="pages"></div>
            </section>
            <div class="map-column"><div id="map" class="map"></div><p class="muted small">Map shows the current page of results.</p></div>
        </div>`;
    const form = $('#filters');
    const list = $('#list');
    const error = $('#catalog-error');
    let applied = {};
    let request = 0;
    const map = mapView('map', ctx);
    bindCompare(list, error);
    if (sessionStorage.getItem('ee.filters')) {
        try {
            const saved = JSON.parse(sessionStorage.getItem('ee.filters'));
            for (const [key, value] of Object.entries(saved)) {
                if (form.elements[key]) form.elements[key].value = value;
            }
        } catch {}
    }
    async function load(page = 0) {
        const current = ++request;
        error.textContent = '';
        error.className = '';
        list.innerHTML = loading;
        $('#pages').replaceChildren();
        map.show([], false);
        try {
            const data = await api('/properties/search' + query({ ...applied, page, size: 12 }), { auth: false, signal: ctx.signal });
            if (!ctx.active() || current !== request) return;
            $('#count').textContent = data.totalElements + ' found';
            list.innerHTML = data.content.length ? data.content.map(item => `
                <article class="listing-card" id="property-${escape(item.id)}">
                    <a href="#property/${id(item.id)}">${photo(item.photoUrl, 'listing-photo')}</a>
                    <div class="listing-info">
                        <a href="#property/${id(item.id)}"><h3>${escape(item.title)}</h3></a>
                        <strong class="price">${escape(money(item.price, item.currency))}</strong>
                        <div class="muted">${escape([item.city, item.region, item.country].filter(Boolean).join(', '))}</div>
                        <div>${escape(item.area)} m² · ${escape(item.rooms)} rooms · ${escape(item.bedrooms)} bedrooms</div>
                        ${item.distanceMeters != null ? '<small>' + (item.distanceMeters / 1000).toFixed(1) + ' km away</small>' : ''}
                        <div class="actions"><a class="btn secondary" href="#property/${id(item.id)}">Details</a>${compareButton(item.id)}</div>
                    </div>
                </article>`).join('') : empty('No properties match your filters.');
            map.show(data.content, !applied.latitude, item => {
                const card = document.getElementById('property-' + item.id);
                card?.scrollIntoView({ behavior: 'smooth', block: 'center' });
                card?.classList.add('highlight');
                setTimeout(() => card?.classList.remove('highlight'), 1400);
            });
            $('#pages').innerHTML = `<button class="secondary" ${data.first ? 'disabled' : ''} id="prev">Previous</button>
                <span>Page ${data.page + 1} of ${Math.max(data.totalPages, 1)}</span>
                <button class="secondary" ${data.last ? 'disabled' : ''} id="next">Next</button>`;
            $('#prev').onclick = () => load(page - 1);
            $('#next').onclick = () => load(page + 1);
        } catch (err) {
            if (ctx.active() && current === request) {
                showError(error, err);
                list.innerHTML = empty('Results could not be loaded. Try search again.');
            }
        }
    }
    function search() {
        const values = formValues(form);
        const geo = [values.latitude, values.longitude, values.radiusKm].filter(value => value !== '');
        if (geo.length !== 0 && geo.length !== 3 || values.sort === 'distance_asc' && geo.length !== 3) {
            showError(error, new Error('Enter latitude, longitude and radius for geographic search.'));
            return;
        }
        for (const key of ['Price', 'Area', 'Rooms', 'Bedrooms']) {
            const min = values['min' + key], max = values['max' + key];
            if (min !== '' && max !== '' && Number(min) > Number(max)) {
                showError(error, new Error('Minimum ' + key.toLowerCase() + ' must not exceed maximum.'));
                return;
            }
        }
        applied = values;
        sessionStorage.setItem('ee.filters', JSON.stringify(applied));
        load();
    }
    form.onsubmit = event => { event.preventDefault(); search(); };
    form.onreset = () => setTimeout(() => { if (ctx.active()) search(); }, 0);
    $('#map-center').onclick = () => {
        const center = map.center();
        if (!center) return showError(error, new Error('Map unavailable. Enter coordinates manually.'));
        form.elements.latitude.value = center.lat.toFixed(8);
        form.elements.longitude.value = (((center.lng + 180) % 360 + 360) % 360 - 180).toFixed(8);
        if (!form.elements.radiusKm.value) form.elements.radiusKm.value = 25;
    };
    search();
}
