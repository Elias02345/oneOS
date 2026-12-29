import { mkdirSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { createServer as createHttpServer } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';
import { networkInterfaces } from 'node:os';
import QRCode from 'qrcode';
import { loadCertificate } from './certificate.js';
import { codexStatus, generateImage } from './codex.js';
import { loadConfig } from './config.js';
import { JobQueue } from './jobs.js';
import { createHandler } from './server.js';

function guessAddress(port) {
  const own = Object.values(networkInterfaces()).flat().find((entry) => entry.family === 'IPv4' && !entry.internal);
  return `https://${own?.address ?? 'localhost'}:${port}`;
}

function pairingLink(config, certificate) {
  const address = config.publicAddress || guessAddress(config.port);
  const link = `oneos-bridge://pair?address=${address}&token=${config.token}`;
  return config.behindProxy ? link : `${link}&fingerprint=${certificate.fingerprint}`;
}

async function pair(config) {
  const certificate = config.behindProxy ? null : loadCertificate(config.dataDir);
  const link = pairingLink(config, certificate);
  console.log(await QRCode.toString(link, { type: 'terminal', small: true, errorCorrectionLevel: 'L' }));
  console.log('In oneOS unter Einstellungen → Anbieter → Codex-Bridge scannen.\n');
  console.log(`Adresse:        ${config.publicAddress || guessAddress(config.port)}`);
  console.log(`Token:          ${config.token}`);
  if (certificate) console.log(`Fingerabdruck:  ${certificate.fingerprint}`);
  if (!config.publicAddress) {
    console.log('\nBRIDGE_ADDRESS ist nicht gesetzt. Im Container ist die erkannte Adresse vom Handy aus meist nicht erreichbar.');
  }
}

function login(config) {
  mkdirSync(config.codexHome, { recursive: true, mode: 0o700 });
  const result = spawnSync(config.codexCommand, ['login', '--device-auth'], {
    stdio: 'inherit',
    env: { ...process.env, CODEX_HOME: config.codexHome },
  });
  process.exitCode = result.status ?? 1;
}

async function serve(config) {
  mkdirSync(config.codexHome, { recursive: true, mode: 0o700 });
  const queue = new JobQueue({
    parallel: config.parallel,
    generate: (order, signal) => generateImage(config, order, signal),
  });
  const handler = createHandler({ token: config.token, queue, status: () => codexStatus(config) });
  const server = config.behindProxy
    ? createHttpServer(handler)
    : createHttpsServer(loadCertificate(config.dataDir), handler);
  server.requestTimeout = 60_000;
  server.listen(config.port, () => {
    console.log(`Bridge läuft auf Port ${config.port}. Codex: ${config.codexCommand}`);
    console.log('Kopplung anzeigen: docker compose exec bridge node src/main.js pair');
  });
  for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => server.close(() => process.exit(0)));
}

const commands = { serve, pair, login };
const command = commands[process.argv[2] ?? 'serve'];
if (!command) {
  console.error('Aufruf: node src/main.js [serve|pair|login]');
  process.exitCode = 2;
} else {
  await command(loadConfig());
}
