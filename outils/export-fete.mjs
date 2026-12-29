// Exporte Kado pour l'anniversaire de l'utilisateur, depuis maquettes/kado-mon-anniversaire.html :
// une image fixe et un dessin vectoriel animé par scène pour le widget, et les pièces animées par FeteView dans l'app.
// Usage, à la racine du projet : node outils/export-fete.mjs   (demande ImageMagick)
import {readFileSync, writeFileSync, mkdirSync} from 'node:fs';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
const run = promisify(execFile);
const html = readFileSync('maquettes/kado-mon-anniversaire.html', 'utf8');
const js = html.split('<script>')[1].split('</script>')[0].split('\nconst rays=')[0];
const k = new Function(js + ';return {secret,party,rain,cake,eye,mouth,armR,arm,note,RND,loop,rr,P,L,Y,YD,R,K}')();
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
const taches = [
  ['moi_fete', `<g transform="translate(-50 -90)">${k.rain(0, 395, 348, 18)}</g>` + dedans(k.party(0)), CADRE, 1.6],
  ['moi_secret', dedans(k.secret(0)), CADRE, 1.6],
];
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

/* ---- Dessins vectoriels animés : Android calcule le mouvement en continu, sans images successives ---- */
const n = v => +(+v).toFixed(2);
const hexa = c => { c = c.trim(); if (c.length === 4) c = '#' + [...c.slice(1)].map(x => x + x).join(''); return c.toUpperCase(); };
/** Traduit le SVG en groupes et tracés Android ; un « @nom » dans une transformation devient un groupe animé. */
function vecteur(svg, mouvements) {
  let compte = 0; const animes = [], piles = []; let sortie = '';
  const attrs = t => Object.fromEntries([...t.matchAll(/([\w-]+)="([^"]*)"/g)].map(m => [m[1], m[2]]));
  const ouvre = transform => {
    let g = 0;
    for (const [, op, brut] of (transform || '').matchAll(/(\w+)\(([^)]*)\)/g)) {
      const args = brut.trim().split(/[\s,]+/);
      const noms = {translate: ['translateX', 'translateY'], scale: ['scaleX', 'scaleY'], rotate: ['rotation', 'pivotX', 'pivotY']}[op];
      if (op === 'scale' && args.length === 1) args.push(args[0]);
      const nom = `g${compte++}`; let a = '';
      args.forEach((v, i) => {
        if (v.startsWith('@')) { const m = mouvements[v.slice(1)]; animes.push([nom, noms[i], m]); v = m.repos; }
        a += ` android:${noms[i]}="${n(v)}"`;
      });
      sortie += `<group android:name="${nom}"${a}>`; g++;
    }
    return g;
  };
  const masques = {}; let masque = null;
  const trace = (d, a) => {
    if (masque) { masques[masque] = d; return; }
    let p = '';
    if (a.fill !== 'none') p += ` android:fillColor="${hexa(a.fill || '#000')}"`;
    if (a.stroke) p += ` android:strokeColor="${hexa(a.stroke)}" android:strokeWidth="${a['stroke-width'] || 1}" android:strokeLineCap="${a['stroke-linecap'] || 'butt'}" android:strokeLineJoin="${a['stroke-linejoin'] || 'miter'}"`;
    sortie += `<path android:pathData="${d.replace(/\s+/g, ' ')}"${p}/>`;
  };
  for (const [, fin, nom, reste] of svg.matchAll(/<(\/?)(\w+)([^>]*)>/g)) {
    if (nom === 'clipPath') { masque = fin ? null : attrs(reste).id; continue; }
    if (fin) { if (nom === 'g') sortie += '</group>'.repeat(piles.pop()); continue; }
    const a = attrs(reste), f = v => +(a[v] || 0);
    let g = ouvre(a.transform);
    if (a['clip-path']) { sortie += `<group><clip-path android:pathData="${masques[a['clip-path'].match(/#([^)]+)/)[1]]}"/>`; g++; }
    if (nom === 'g') { piles.push(g); continue; }
    if (nom === 'path') trace(a.d, a);
    else if (nom === 'rect') {
      const [x, y, l, h] = ['x', 'y', 'width', 'height'].map(f), r = Math.min(f('rx'), l / 2, h / 2);
      trace(r ? `M${n(x + r)} ${n(y)}h${n(l - 2 * r)}a${r} ${r} 0 0 1 ${r} ${r}v${n(h - 2 * r)}a${r} ${r} 0 0 1 ${-r} ${r}h${n(2 * r - l)}a${r} ${r} 0 0 1 ${-r} ${-r}v${n(2 * r - h)}a${r} ${r} 0 0 1 ${r} ${-r}z` : `M${x} ${y}h${l}v${h}h${-l}z`, a);
    } else if (nom === 'ellipse' || nom === 'circle') {
      const rx = f(nom === 'circle' ? 'r' : 'rx'), ry = f(nom === 'circle' ? 'r' : 'ry');
      trace(`M${n(f('cx') - rx)} ${n(f('cy'))}a${rx} ${ry} 0 1 0 ${2 * rx} 0a${rx} ${ry} 0 1 0 ${-2 * rx} 0z`, a);
    } else throw new Error('élément non prévu : ' + nom);
    sortie += '</group>'.repeat(g);
  }
  const anim = ([nom, prop, m]) => {
    const tete = `android:duration="${m.ms}" android:repeatCount="infinite" android:repeatMode="${m.boucle ? 'restart' : 'reverse'}"${m.apres ? ` android:startOffset="${m.apres}"` : ''}`;
    const courbe = {cosinus: '0.37,0,0.63,1', rebond: '0.47,0,0.745,0.715'}[m.courbe];
    const lisse = '<aapt:attr name="android:interpolator">' + (courbe ? (c => `<pathInterpolator android:controlX1="${c[0]}" android:controlY1="${c[1]}" android:controlX2="${c[2]}" android:controlY2="${c[3]}"/>`)(courbe.split(',')) : '<linearInterpolator/>') + '</aapt:attr>';
    const corps = m.cles
      ? `<objectAnimator ${tete}>${lisse}<propertyValuesHolder android:propertyName="${prop}" android:valueType="floatType">${m.cles.map(([t, v]) => `<keyframe android:fraction="${t}" android:value="${v}"/>`).join('')}</propertyValuesHolder></objectAnimator>`
      : `<objectAnimator ${tete} android:propertyName="${prop}" android:valueFrom="${m.de}" android:valueTo="${m.a}" android:valueType="floatType">${lisse}</objectAnimator>`;
    return `<target android:name="${nom}"><aapt:attr name="android:animation">${corps}</aapt:attr></target>`;
  };
  const [x, y, l, h] = CADRE;
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- Produit par outils/export-fete.mjs : ne pas modifier à la main. -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">
<aapt:attr name="android:drawable"><vector android:width="${l}dp" android:height="${h}dp" android:viewportWidth="${l}" android:viewportHeight="${h}">
<group android:translateX="${-x}" android:translateY="${-y}">
${sortie.replace(/></g, '>\n<')}
</group></vector></aapt:attr>
${animes.map(anim).join('\n')}
</animated-vector>
`;
}
/** Remplace chaque valeur attendue par un nom animé ; échoue si la maquette a changé. */
const anime = (svg, paires) => paires.reduce((s, [de, a]) => {
  if (!s.includes(de)) throw new Error('introuvable dans la maquette : ' + de);
  return s.replaceAll(de, a);
}, dedans(svg));

// Une danse complète dure 1,36 s
const D = 680, va = (de, a, repos = de, ms = D) => ({de, a, repos, ms, courbe: 'cosinus'});
const flammes = [0, 1, 2].map(i => [`f${i}`, va(-8, 8, 0, 230 + i * 50)]);
let feu = 0;
const fete = anime(k.party(0), [
  ['rotate(0 150 260)', 'rotate(@corps 150 260)'], ['translate(-2 -62) rotate(-5 150 110)', 'translate(-2 @saut) rotate(@couvercle 150 110)'],
  ['translate(0 -62)', 'translate(0 @saut)'], ['rotate(-8 60 226)', 'rotate(@gauche 60 226)'], ['rotate(8 240 226)', 'rotate(@droite 240 226)'],
]).replace(/rotate\([-\d.e]+\) scale\(1 [\d.]+\)/g, () => `rotate(@f${feu++}) scale(1 @flamme)`);
if (feu !== 3) throw new Error('flammes introuvables');
// Trois rideaux de confettis, chacun répété au-dessus de lui-même pour tomber sans fin
const [, , L, H] = CADRE;
const pluie = [0, 1, 2].map(c => `<g transform="translate(-50 -90)"><g transform="translate(0 @pluie${c})">` + k.RND.slice(c * 6, c * 6 + 6).flatMap(q => [0, -H].map(d =>
  k.rr(-7, -4.5, 14, 9, 3, q.c, `transform="translate(${n(q.x * L)} ${n(q.y * H + d)}) rotate(${n(q.r * 360)})"`))).join('') + '</g></g>').join('');
writeFileSync('app/src/main/res/drawable/moi_fete_anime.xml', vecteur(pluie + fete, {
  corps: va(-3.5, 3.5, 0), couvercle: va(-9, -1, -5), gauche: va(-22, 6, -8), droite: va(-6, 22, 8),
  saut: {de: -71, a: -62, repos: -62, ms: D / 2, courbe: 'rebond'}, flamme: va(.9, 1.1, 1, 190), ...Object.fromEntries(flammes),
  ...Object.fromEntries([3400, 4100, 4900].map((ms, i) => [`pluie${i}`, {de: 0, a: H, repos: 0, ms, boucle: true}])),
}));

const S = 2720, frisson = (base, f) => ({ms: S, boucle: true, repos: base, cles: [[0, base], [.55, base], [.581, base + 2.2 * f], [.644, base - 2.2 * f], [.706, base + 2.2 * f], [.769, base - 2.2 * f], [.8, base], [1, base]]});
const monte = (de, a, apres) => ({ms: S, boucle: true, repos: (de + a) / 2, cles: [[0, de], [1, a]], apres});
const bulle = (t, apres) => ({ms: S, boucle: true, repos: t, cles: [[0, 0], [.12, t], [.85, t], [1, 0]], apres});
const secret = anime(k.secret(0, {x: k.note(2, '@h1', '@t1', 1).replace('scale(@t1)', 'scale(@t1 @t1)') + k.note(-32, '@h2', '@t2', 1).replace('scale(@t2)', 'scale(@t2 @t2)')}), [
  ['rotate(-2 150 260)', 'rotate(@corps 150 260)'], ['translate(0 -13) rotate(5 150 110)', 'translate(0 @leve) rotate(@penche 150 110)'],
]);
writeFileSync('app/src/main/res/drawable/moi_secret_anime.xml', vecteur(secret, {
  corps: va(-3.2, -.8, -2, S / 2), leve: frisson(-13, 1), penche: frisson(5, .5),
  h1: monte(236, 192, 0), t1: bulle(.85, 0), h2: monte(204, 164, S / 2), t2: bulle(.62, S / 2),
}));
console.log('2 dessins animés');
