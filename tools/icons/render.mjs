// Copied from SkyGlass (tools/site/render.mjs, same author, MIT) for the app icons of redesign R5.
// Renders a page to a picture with the Chrome that is installed: the link preview (site/assets/og.png) and the README's banner,
// buttons' previews and cards (docs/readme). No package to install - Node 22 or newer and Chrome are enough.
//
//   node tools/site/render.mjs <page> <out.webp|.png|.jpg> <width> <height> [--scale 2] [--clear] [--wait 1500] [--calm]
//
// <page> is an address or a file (tools/readme/banner.html, with ?query if the page reads one). --clear keeps what the page leaves
// unpainted see-through (rounded corners), --calm asks the page for less motion (the browser's "prefers-reduced-motion"), --wait is the
// time after loading before the picture is taken.
import { spawn } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const args = process.argv.slice(2);
const flag = name => { const i = args.indexOf(`--${name}`); return i < 0 ? null : args.splice(i, /^(clear|calm)$/.test(name) ? 1 : 2)[1] ?? true; };
const scale = Number(flag('scale') || 1), clear = !!flag('clear'), calm = !!flag('calm'), wait = Number(flag('wait') || 1500);
const [page, out, width, height] = args;
if (!page || !out || !width || !height) {
	console.error('usage: node tools/site/render.mjs <page> <out.webp|.png|.jpg> <width> <height> [--scale 2] [--clear] [--wait 1500] [--calm]');
	process.exit(2);
}
const chrome = process.env.CHROME || ['C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'].find(existsSync);
if (!chrome) { console.error('Chrome not found - set CHROME to its path'); process.exit(2); }
const [file, query = ''] = page.split('?');
const url = /^https?:/.test(page) ? page : pathToFileURL(resolve(file)).href + (query ? `?${query}` : '');
const format = out.endsWith('.png') ? 'png' : out.endsWith('.webp') ? 'webp' : 'jpeg';

const profile = mkdtempSync(join(tmpdir(), 'render-'));
const browser = spawn(chrome, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', '--allow-file-access-from-files', '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], { stdio: ['ignore', 'ignore', 'pipe'] });
const done = code => { try { browser.kill(); } catch { /* gone already */ } setTimeout(() => { try { rmSync(profile, { recursive: true, force: true }); } catch { /* still held: the system tidies its temp folder */ } process.exit(code); }, 300); };
const sleep = ms => new Promise(r => setTimeout(r, ms));

const endpoint = await new Promise((ok, fail) => {
	let text = '';
	browser.stderr.on('data', d => { text += d; const m = /DevTools listening on (ws:\S+)/.exec(text); if (m) ok(m[1]); });
	browser.on('exit', () => fail(new Error('Chrome closed before it was ready')));
	setTimeout(() => fail(new Error('Chrome did not start in 20 s')), 20000);
}).catch(e => { console.error(e.message); done(1); });

const ws = new WebSocket(endpoint);
await new Promise((ok, fail) => { ws.onopen = ok; ws.onerror = () => fail(new Error('no connection to Chrome')); });
let id = 0;
const waiting = new Map(), events = [];
ws.onmessage = e => {
	const m = JSON.parse(e.data);
	if (m.id && waiting.has(m.id)) { const [ok, fail] = waiting.get(m.id); waiting.delete(m.id); m.error ? fail(new Error(m.error.message)) : ok(m.result); } else if (m.method) events.push(m.method);
};
const send = (method, params = {}, sessionId) => new Promise((ok, fail) => { waiting.set(++id, [ok, fail]); ws.send(JSON.stringify({ id, method, params, sessionId })); });

try {
	const { targetId } = await send('Target.createTarget', { url: 'about:blank' });
	const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true });
	const tab = (method, params) => send(method, params, sessionId);
	await tab('Page.enable');
	await tab('Emulation.setDeviceMetricsOverride', { width: Number(width), height: Number(height), deviceScaleFactor: scale, mobile: false });
	await tab('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: calm ? 'reduce' : 'no-preference' }] });
	if (clear) await tab('Emulation.setDefaultBackgroundColorOverride', { color: { r: 0, g: 0, b: 0, a: 0 } });
	await tab('Page.navigate', { url });
	for (let n = 0; n < 200 && !events.includes('Page.loadEventFired'); n++) await sleep(100);
	await sleep(wait);
	const shot = await tab('Page.captureScreenshot', { format, ...(format === 'png' ? {} : { quality: 90 }) });
	writeFileSync(out, Buffer.from(shot.data, 'base64'));
	console.log(`${out}: ${width} x ${height}${scale !== 1 ? ` @${scale}` : ''}, ${Buffer.byteLength(shot.data, 'base64')} bytes`);
	done(0);
} catch (e) {
	console.error(e.message);
	done(1);
}
