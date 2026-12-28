// Compile une version étiquetée et la signe : node outils/signer.mjs v0.1
// La clé reste hors du dépôt (KADO_CLE pour un autre emplacement) ; apksigner demande le mot de passe lui-même.
import { spawnSync } from 'node:child_process';
import { copyFileSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { homedir } from 'node:os';
import { join, resolve } from 'node:path';

const tag = process.argv[2];
const stop = m => { console.error(m); process.exit(1); };
if (!/^v\d+(\.\d+)+$/.test(tag ?? '')) stop('Indique une étiquette, par exemple : node outils/signer.mjs v0.1');
const cle = process.env.KADO_CLE ?? join(homedir(), 'kado-cle', 'kado.p12');
if (!existsSync(cle)) stop(`Clé introuvable : ${cle}`);

const win = process.platform === 'win32';
const sdk = process.env.ANDROID_HOME ?? join(process.env.LOCALAPPDATA ?? homedir(), 'Android', 'Sdk');
const jdk = process.env.JAVA_HOME ?? 'C:/Program Files/Android/Android Studio/jbr';
const outils = readdirSync(join(sdk, 'build-tools')).filter(v => /^\d+(\.\d+)*$/.test(v)).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).at(-1);
const apksigner = join(sdk, 'build-tools', outils, 'lib', 'apksigner.jar');
const lance = (cmd, args, o = {}) => { if (spawnSync(cmd, args, { stdio: 'inherit', ...o }).status !== 0) stop('Arrêt : cette étape a échoué.'); };
const java = join(jdk, 'bin', win ? 'java.exe' : 'java');

// Copie propre de l'étiquette : un fichier modifié mais non enregistré ne peut pas se glisser dans l'app.
const copie = resolve('build', 'version');
rmSync(copie, { recursive: true, force: true });
lance('git', ['-c', 'advice.detachedHead=false', 'clone', '-q', '-c', 'core.autocrlf=false', '--branch', tag, '.', copie]);
const env = { ...process.env, JAVA_HOME: jdk, ANDROID_HOME: sdk };
const taches = ['--console=plain', '-q', '--no-build-cache', 'testDebugUnitTest', 'assembleRelease'];
if (win) lance('cmd', ['/c', join(copie, 'gradlew.bat'), ...taches], { cwd: copie, env });
else lance('./gradlew', taches, { cwd: copie, env });

mkdirSync('build/publication', { recursive: true });
const apk = resolve('build', 'publication', `kado-${tag}.apk`);
copyFileSync(join(copie, 'app/build/outputs/apk/release/app-release-unsigned.apk'), apk);
console.log('App compilée. Mot de passe de la clé :');
lance(java, ['--enable-native-access=ALL-UNNAMED', '-jar', apksigner, 'sign', '--ks', cle, '--alignment-preserved', '--v1-signing-enabled', 'false', ...(process.env.KADO_PASSE ? ['--ks-pass', 'env:KADO_PASSE'] : []), apk]);
lance(java, ['--enable-native-access=ALL-UNNAMED', '-jar', apksigner, 'verify', '--print-certs', apk]);
rmSync(`${apk}.idsig`, { force: true });
console.log(`\nPrête : ${apk}\nSHA-256 : ${createHash('sha256').update(readFileSync(apk)).digest('hex')}`);
