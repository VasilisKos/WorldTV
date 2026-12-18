import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';

const page = readFileSync(new URL('../../main/java/app/worldtv/CompanionPage.java', import.meta.url), 'utf8');
const script = page.split('<script>')[1].split('</script>')[0];

/** Just enough of a page for the Stats charts to be drawn into. */
function element(tag) {
    return {tag, children: [], style: {}, attributes: {}, className: '',
        append(...kids) { this.children.push(...kids); }, setAttribute(k, v) { this.attributes[k] = v; },
        replaceChildren(...kids) { this.children = kids.filter(k => k !== ''); }, querySelectorAll: () => [],
        get textContent() { return this.children.map(c => typeof c === 'string' ? c : c.textContent).join(''); }};
}
const find = (e, cls) => e.className === cls ? e : e.children.filter(c => typeof c !== 'string').map(c => find(c, cls)).find(Boolean);

function page_() {
    const document = {createElement: element, createElementNS: (ns, tag) => element(tag), querySelectorAll: () => [], addEventListener() {},
        getElementById: () => element('div'), activeElement: {tagName: 'BODY', classList: {contains: () => false}}};
    const browser = {document, fetch: () => new Promise(() => {}), location: {hash: ''}, window: {addEventListener() {}},
        ICON_TABLE: {}, setInterval() {}, setTimeout, clearTimeout, AbortController};
    runInNewContext(script, browser);
    return browser;
}

// Owner (2026-12-17): without a scale, a bar's height said nothing. The app sends the step; the bars fit its marks.
test('the charts have a time scale in the step the app sends', () => {
    const min = 60000;
    const box = page_().chart('Last 14 days', {bars: [[30 * min, 10 * min], [0, 0], [5 * min, 0]], step: 15 * min}, false);
    const scale = find(box, 'scale');
    assert.deepEqual(scale.children.map(s => s.textContent), ['45 min', '30 min', '15 min', '0']);
    const bars = find(box, 'chart').children.map(c => c.children[0].style.height);
    assert.equal(bars[0], 100 * 40 / 45 + '%', 'the tallest bar reaches 40 of the scale\'s 45 minutes');
    assert.equal(bars[1], '0%');

    // Owner (2026-12-17): no box around today's bar; the reading under the chart names today.
    assert.deepEqual(find(box, 'chart').children.map(c => c.className), ['', '', ''], 'a bar in a box of its own');
    assert.ok(!page.includes('.chart>div.now'), 'the page still draws a box around a bar');

    const hours = page_().chart('Month by month', {bars: [[150 * min, 0]], step: 60 * min}, true);
    assert.deepEqual(find(hours, 'scale').children.map(s => s.textContent), ['3 h', '2 h', '1 h', '0']);
});

// Found while testing (2026-12-17): Habits said "1 days". One day is "1 day", as in the app.
test('streaks of one day say "1 day"', () => {
    const browser = page_();
    assert.equal(browser.days(1), '1 day');
    assert.equal(browser.days(0), '0 days');
    assert.equal(browser.days(12), '12 days');
    assert.ok(!/\+' days'/.test(script), 'a count of days written without days()');
});
