import { api, query } from './api.js';
import { escape, money, date, showError, empty } from './ui.js';

export function analyticsParams(property) {
    return {
        zipCode: property.location.zipCode,
        countryCode: property.location.country,
        currency: property.currency,
        area: property.area,
        bedrooms: property.bedrooms
    };
}
export function fetchAnalytics(property, signal) {
    const params = analyticsParams(property);
    const { currency, ...rest } = params;
    const get = path => api(path, { auth: false, signal });
    return Promise.allSettled([
        get('/analytics/rent-estimate' + query(params)),
        get('/analytics/gross-yield' + query({ ...rest, price: property.price, priceCurrency: currency })),
        get('/analytics/rent-history' + query(params)),
        get('/analytics/market-history' + query({ territoryLevel: 'zip', zipCode: params.zipCode }))
    ]);
}
function metric(label, value, meta) {
    return '<div class="metric"><small>' + escape(label) + '</small><strong>' +
        escape(value) + '</strong><small>' + escape(meta || '') + '</small></div>';
}
export function metricValues(rent, gross) {
    return {
        rent: rent?.estimatedMonthlyRent == null ? '—' : money(rent.estimatedMonthlyRent, rent.currency),
        yield: gross?.grossAnnualYieldPercent == null ? '—' : Number(gross.grossAnnualYieldPercent).toFixed(2) + '%',
        annual: gross?.grossAnnualRent == null ? '—' : money(gross.grossAnnualRent, gross.rentalCurrency)
    };
}
function trend(points, valueKey, labelKey, format) {
    const rows = points.filter(point => point[valueKey] != null && Number.isFinite(Number(point[valueKey])));
    if (!rows.length) return empty('No historical data available.');
    const max = Math.max(1, ...rows.map(point => Math.abs(Number(point[valueKey]))));
    return '<div class="trend">' + rows.map(point => {
        const width = Math.abs(Number(point[valueKey])) / max * 100;
        return '<div class="trend-row"><span>' + escape(point[labelKey]) + '</span><div class="trend-track"><div style="width:' +
            width + '%"></div></div><strong>' + escape(format(point[valueKey])) + '</strong></div>';
    }).join('') + '</div>';
}
export async function renderAnalytics(element, property, ctx) {
    const results = await fetchAnalytics(property, ctx.signal);
    if (!ctx.active()) return;
    const [rent, gross, history, market] = results.map(result => result.status === 'fulfilled' ? result.value : null);
    const values = metricValues(rent, gross);
    const notes = [rent?.message || rent?.reason, gross?.message || gross?.reason].filter(Boolean);
    const groups = new Map();
    for (const point of market?.points || []) {
        const key = [point.metricName, point.territoryLevel, point.zipCode || point.regionCode].filter(Boolean).join(' · ');
        if (!groups.has(key)) groups.set(key, []);
        groups.get(key).push(point);
    }
    element.innerHTML = `
        <div class="metrics">
            ${metric('Estimated monthly rent', values.rent, rent?.source?.name)}
            ${metric('Gross annual yield', values.yield, 'Before operating costs')}
            ${metric('Gross annual rent', values.annual, gross?.rentalFiscalYear ? 'HUD FY ' + gross.rentalFiscalYear : '')}
        </div>
        ${notes.map(note => '<p class="notice">' + escape(note) + '</p>').join('')}
        ${rent?.methodology ? '<p class="muted small">Method: ' + escape(rent.methodology) + ' · Data loaded: ' + escape(date(rent.dataLoadedAt)) + '</p>' : ''}
        ${gross?.methodology ? '<p class="muted small">' + escape(gross.methodology) + '</p>' : ''}
        <div id="analytics-errors"></div>
        <h3>Rental history</h3>
        ${history?.points?.length ? trend(history.points, 'estimatedMonthlyRent', 'fiscalYear', value => money(value, history.currency)) : empty(history?.message || 'No rental history available.')}
        <h3>Market history</h3>
        ${groups.size ? [...groups].map(([key, points]) => '<h4>' + escape(key) + '</h4>' +
            trend(points, 'value', 'periodDate', value => Number(value).toLocaleString()) +
            '<p class="muted small">Source: ' + escape(points[0].source?.name || points[0].source?.code || '') + '</p>').join('') : empty('No market history available.')}
    `;
    const labels = ['Rent estimate', 'Gross yield', 'Rent history', 'Market history'];
    results.forEach((result, index) => {
        if (result.status !== 'rejected') return;
        const row = document.createElement('p');
        showError(row, result.reason);
        row.prepend(labels[index] + ': ');
        element.querySelector('#analytics-errors').append(row);
    });
}
