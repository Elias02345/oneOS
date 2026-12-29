import { randomBytes } from 'node:crypto';
import { chmodSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const TOKEN_PATTERN = /^[A-Za-z0-9_-]{32,128}$/;

function integer(name, value, fallback, min, max) {
  if (value === undefined || value === '') return fallback;
  const number = Number(value);
  if (!Number.isInteger(number) || number < min || number > max) {
    throw new Error(`${name} muss eine ganze Zahl von ${min} bis ${max} sein`);
  }
  return number;
}

/** Liest die Einstellungen aus der Umgebung. Das Token wird beim ersten Start erzeugt und danach wiederverwendet. */
export function loadConfig(env = process.env) {
  const dataDir = env.BRIDGE_DATA_DIR || '/data';
  mkdirSync(dataDir, { recursive: true, mode: 0o700 });
  return {
    dataDir,
    codexHome: env.CODEX_HOME || join(dataDir, 'codex'),
    codexCommand: env.BRIDGE_CODEX_COMMAND || 'codex',
    port: integer('BRIDGE_PORT', env.BRIDGE_PORT, 8787, 1, 65535),
    /** Adresse, unter der das Handy die Bridge erreicht. */
    publicAddress: (env.BRIDGE_ADDRESS || '').replace(/\/+$/, ''),
    parallel: integer('BRIDGE_PARALLEL', env.BRIDGE_PARALLEL, 2, 1, 6),
    timeoutMs: integer('BRIDGE_TIMEOUT_SECONDS', env.BRIDGE_TIMEOUT_SECONDS, 420, 30, 3600) * 1000,
    /** Hinter einem eigenen Reverse-Proxy mit gültigem Zertifikat entfällt die Bindung an das eigene Zertifikat. */
    behindProxy: env.BRIDGE_BEHIND_PROXY === 'true',
    token: loadToken(dataDir),
  };
}

function loadToken(dataDir) {
  const file = join(dataDir, 'token');
  if (existsSync(file)) {
    const token = readFileSync(file, 'utf8').trim();
    if (!TOKEN_PATTERN.test(token)) throw new Error(`${file} enthält kein gültiges Token`);
    return token;
  }
  const token = randomBytes(32).toString('base64url');
  writeFileSync(file, `${token}\n`, { mode: 0o600 });
  chmodSync(file, 0o600);
  return token;
}
