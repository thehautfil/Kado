// Exporte les poses de Kado depuis maquettes/kado-v4.html vers app/src/main/res/drawable-nodpi (WebP).
// Usage, à la racine du projet : node outils/export-kado.mjs   (demande ImageMagick)
import {readFileSync, writeFileSync, mkdirSync} from 'node:fs';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
const run = promisify(execFile);
const html = readFileSync('maquettes/kado-v4.html', 'utf8');
const js = html.split('<script>')[1].split('</script>')[0].split('\nconst $=')[0];
const {F, C, kado, shades} = new Function(js + ';return {F,C,kado,shades}')();
const cos = i => { const o = C[i][2]; return o.sun ? {...o, mid: shades()} : o; };
const poses = {
  endormi: F.sleep, juge: F.judge, emerveille: F.wow, panique: F.panic, fete: F.party, triste: F.sad,
  normal: F.normal, couronne: {...cos(1), e: {mode: 'joy'}, m: 'open'}, detective: cos(3), noel: cos(4), halloween: cos(5), ete: cos(6),
};
mkdirSync('build/svg', {recursive: true});
// Cadre commun, repris dans WidgetRenderer : x de -20 à 320, y de -40 à 258
const save = async (name, svg, box, w, h) => {
  const f = `build/svg/${name}.svg`;
  writeFileSync(f, svg.replace(/<svg [^>]*>/, `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${box}" width="${w}" height="${h}">`));
  await run('magick', ['-background', 'none', f, '-define', 'webp:lossless=true', `app/src/main/res/drawable-nodpi/${name}.webp`]);
};
await Promise.all([
  ...Object.entries(poses).map(([n, o]) => save('kado_' + n, kado(o), '-20 -40 340 298', 1020, 894)),
  // Icône : la boîte est prolongée vers le bas pour sortir du cadre, quelle que soit la forme choisie par le lanceur.
  save('ic_kado', kado({...F.normal, m: 'open'}).replace('M46 116H254L246 330H54z', 'M46 116H254L239 510H61z').replace('M201 116h30v214h-30z', 'M201 116h30v394h-30z'), '-62 -98 460 460', 432, 432),
]);
