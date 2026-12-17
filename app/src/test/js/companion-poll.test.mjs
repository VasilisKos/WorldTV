import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import {setImmediate} from 'node:timers/promises';

const page = readFileSync(new URL('../../main/java/app/worldtv/CompanionPage.java', import.meta.url), 'utf8');
const script = page.split('<script>')[1].split('</script>')[0];

test('retry failed settings and channels once, then leave unchanged revisions alone', async () => {
    const calls = {};
    const elements = {};
    const document = {
        querySelectorAll: () => [], addEventListener() {},
        getElementById: id => elements[id] ??= {querySelectorAll: () => []},
        activeElement: {tagName: 'BODY', classList: {contains: () => false}}
    };
    async function fetch(path) {
        calls[path] = (calls[path] || 0) + 1;
        if (path === '/worldtv/status') return {ok: true, text: async () => '7 8'};
        if (calls[path] === 1) return {ok: false, status: 503};
        return {ok: true, json: async () => path.endsWith('settings.json')
            ? {rev: 7, sections: []} : {rev: 8, tv: [], radio: []}};
    }
    const browser = {document, fetch, location: {hash: ''}, window: {addEventListener() {}},
        ICON_TABLE: {}, setInterval() {}, setTimeout, clearTimeout, AbortController};
    runInNewContext(script, browser); // includes the initial poll
    await setImmediate();
    await browser.poll();
    await setImmediate();
    await browser.poll();
    await setImmediate();
    assert.deepEqual(calls, {'/worldtv/status': 3, '/worldtv/settings.json': 2, '/worldtv/channels.json': 2});
    assert.equal(elements.addMsg.textContent, "");
    assert.equal(elements.setMsg.textContent, "");
});
