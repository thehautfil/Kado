// Exporte Kado pour l'anniversaire de l'utilisateur, depuis maquettes/kado-mon-anniversaire.html :
// huit images par scène pour le widget, et les pièces animées par FeteView dans l'app.
// Usage, à la racine du projet : node outils/export-fete.mjs   (demande ImageMagick)
import {readFileSync, writeFileSync, mkdirSync} from 'node:fs';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
const run = promisify(execFile);
const html = readFileSync('maquettes/kado-mon-anniversaire.html', 'utf8');
const js = html.split('<script>')[1].split('</script>')[0].split('\nconst rays=')[0];
const k = new Function(js + ';return {secret,party,rain,cake,eye,mouth,armR,arm,loop,rr,P,L,Y,YD,R,K}')();
mkdirSync('build/svg', {recursive: true});
const dedans = svg => svg.replace(/^<svg [^>]*>/, '').replace(/<\/svg>\s*$/, '');
/** [x, y, l, h] dans le repère de dessin de Kado, [e] pixels par unité. */
const save = async (nom, corps, [x, y, l, h], e) => {
  const f = `build/svg/${nom}.svg`;
  writeFileSync(f, `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${x} ${y} ${l} ${h}" width="${Math.round(l * e)}" height="${Math.round(h * e)}">${corps}</svg>`);
  await run('magick', ['-background', 'none', f, '-define', 'webp:lossless=true', `app/src/main/res/drawable-nodpi/${nom}.webp`]);
};
// Cadre repris dans Dessin.kt : x de -50 à 345, y de -90 à 258
const CADRE = [-50, -90, 395, 348];
const taches = [...Array(8).keys()].flatMap(i => [
  [`moi_fete_${i}`, `<g transform="translate(-50 -90)">${k.rain(i / 8, 395, 348, 18)}</g>` + dedans(k.party(i / 8)), CADRE, 1.6],
  [`moi_secret_${i}`, dedans(k.secret(i / 8)), CADRE, 1.6],
]);
const corps = (e, m, mid = '') => `<path d="M46 116H254L246 330H54z" fill="${k.P}"/><path d="M201 116h30v214h-30z" fill="${k.Y}"/><ellipse cx="60" cy="220" rx="16" ry="10" fill="${k.R}"/><ellipse cx="184" cy="220" rx="14" ry="10" fill="${k.R}"/>${k.eye(86, -1, e)}${k.eye(162, 1, e)}${k.mouth[m]}${mid}`;
const glacage = k.secret(0).match(/<path d="M52 112H122[^>]*>/)[0];
const CORPS = [40, 110, 220, 220];
taches.push(
  ['piece_corps_joie', corps({mode: 'joy'}, 'open'), CORPS, 3.3],
  ['piece_corps_oh', corps({dot: 1}, 'dot', glacage), CORPS, 3.3],
  ['piece_corps_secret', corps({look: [10, -10]}, 'dot', glacage), CORPS, 3.3],
  ['piece_couvercle', k.rr(30, 84, 240, 50, 18, k.L) + k.rr(201, 84, 30, 50, 0, k.Y) + `<g transform="translate(216 86)">${k.loop(-1)(0)}${k.loop(1)(0)}<rect x="-19" y="-14" width="38" height="32" rx="14" fill="${k.YD}"/></g>`, [20, 10, 300, 130], 3.3],
  ['piece_gateau', k.cake(0), [46, 120, 208, 134], 3.3],
  ['piece_bras_gauche', k.arm('M60 226Q14 214 12 164'), [-12, 140, 100, 112], 3.3],
  ['piece_bras_droit', k.arm('M240 226Q292 210 288 156'), [214, 132, 98, 120], 3.3],
);
for (let i = 0; i < taches.length; i += 6) await Promise.all(taches.slice(i, i + 6).map(t => save(...t)));
console.log(taches.length + ' images');
