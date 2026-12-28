// Génère maquettes/planche-1.png (yeux carrés) et planche-2.png (yeux en écho au nœud).
// Usage, à la racine du projet : node outils/planches.mjs   (demande Chrome)
import {readFileSync, writeFileSync, mkdirSync} from 'node:fs';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
import {pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
const run = promisify(execFile), chrome = process.env.CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const js = readFileSync('maquettes/kado-v4.html', 'utf8').split('<script>')[1].split('</script>')[0].split('\nconst $=')[0];
const font = pathToFileURL(resolve('app/src/main/res/font/nunito.ttf')).href;
mkdirSync('build/planches', {recursive: true});
const page = i => `<!DOCTYPE html><meta charset="utf-8"><style>
@font-face{font-family:N;src:url("${font}");font-weight:200 1000}
*{box-sizing:border-box;margin:0}body{width:1600px;height:2000px;background:#fff6ec;color:#2b1650;font:800 30px/1.2 N;padding:56px;display:flex;flex-direction:column;gap:22px}
svg{overflow:visible;display:block;position:absolute}
.top{height:500px;border-radius:56px;background:#ffd9e6;position:relative;overflow:hidden}
.top h1{position:absolute;left:64px;top:150px;font-size:150px;font-weight:900;line-height:1}.top p{position:absolute;left:72px;top:320px;font-size:44px}
.top svg{width:560px;right:120px;bottom:-78px}
.g{display:grid;grid-template-columns:repeat(4,1fr);gap:22px}
.c{height:318px;border-radius:44px;position:relative;overflow:hidden}.c b{position:absolute;left:24px;top:16px;font-weight:900;z-index:1}
.c svg{width:316px;left:50%;margin-left:-158px;bottom:-45px}
.k svg{width:276px;margin-left:-138px;bottom:-39px}
.r{display:grid;grid-template-columns:1fr 1fr;gap:22px}.w{height:326px;border-radius:52px;position:relative;overflow:hidden}
.t{position:absolute;left:40px;top:34px;bottom:34px;width:300px;display:flex;flex-direction:column;z-index:1}.n{font-size:100px;font-weight:900;line-height:.95}.n small{font-size:36px;margin-left:6px}.h{font-size:58px;font-weight:900;line-height:1}
.l{margin-top:10px;font-weight:700}.who{margin-top:auto}.w svg{width:396px;right:-14px;bottom:-56px}
</style><body><script>${js}
sys=${i};
const dk=c=>c==='#4a3aa8'?';color:#fff':'';
const card=(t,c,o)=>'<div class="c" style="background:'+c+dk(c)+'"><b>'+t+'</b>'+kado(o)+'</div>';
const pick=['joy','sleep','judge','angry','panic','sad','love','sus'].map(k=>X.find(x=>x[1]===k));
const wid=([k,c,a,l,w])=>'<div class="w" style="background:'+c+'"><div class="t">'+a+'<div class="l">'+l+'</div><div class="who">'+w+'</div></div>'+kado(F[k])+'</div>';
document.body.innerHTML='<div class="top"><h1>Kado</h1><p>Proposition ${i + 1}</p>'+kado({rot:-5,ly:-8,lr:3,e:{},m:'open',back:up})+'</div><div class="g">'+pick.map(([t,k,c])=>card(t,c,F[k])).join('')+'</div><div class="g k">'+[0,3,4,5].map(j=>card(C[j][0].replace('Soirée d’anniversaire','Anniversaire'),C[j][1],C[j][2])).join('')+'</div><div class="r">'+[WD[2],WD[3]].map(wid).join('')+'</div>';
</script>`;
await Promise.all([0, 1].map(async i => {
  const f = resolve(`build/planches/p${i + 1}.html`);
  writeFileSync(f, page(i));
  await run(chrome, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--allow-file-access-from-files', `--user-data-dir=${resolve('build/planches/profil' + i)}`, '--window-size=1600,2000', '--virtual-time-budget=3000', `--screenshot=${resolve(`maquettes/planche-${i + 1}.png`)}`, pathToFileURL(f).href], {timeout: 50000});
}));
