// Renders tools/icons/apps.html (redesign R5): the game's two sheets (8 columns of 64 and of 128 px, textures/gui/apps_64.png and
// apps_128.png - Chrome scales down cleanly, so the game never has to shrink much) and every icon as a
// 1024 x 1024 master into docs/brand/app-icons/<name>.png. Needs Node 22+ and Chrome; run in the project folder:
//   node tools/icons/render-apps.mjs
import { execFileSync } from 'node:child_process';
import { mkdirSync, readFileSync } from 'node:fs';

const mod = JSON.parse(readFileSync('src/main/resources/fabric.mod.json', 'utf8')).id;
const html = readFileSync('tools/icons/apps.html', 'utf8');
const names = [...html.matchAll(/^\t\['([a-z_]+)',/gm)].map(m => m[1]);
const rows = Math.ceil(names.length / 8);
const render = (page, out, w, h) => execFileSync(process.execPath, ['tools/icons/render.mjs', page, out, String(w), String(h), '--scale', '2', '--clear', '--wait', '300'], { stdio: 'inherit' });

for (const px of [64, 128]) render(`tools/icons/apps.html?size=${px / 2}`, `src/main/resources/assets/${mod}/textures/gui/apps_${px}.png`, 8 * px / 2, rows * px / 2);
mkdirSync('docs/brand/app-icons', { recursive: true });
names.forEach((name, i) => render(`tools/icons/apps.html?only=${i}&size=512`, `docs/brand/app-icons/${name}.png`, 512, 512));
console.log(`${names.length} icons: ${names.join(', ')}`);
