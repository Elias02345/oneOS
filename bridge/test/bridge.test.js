import assert from 'node:assert/strict';
import { existsSync, mkdtempSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { loadCertificate } from '../src/certificate.js';
import { buildArguments, codexStatus, generateImage } from '../src/codex.js';
import { loadConfig } from '../src/config.js';
import { JobQueue } from '../src/jobs.js';
import { createHandler, parseOrder } from '../src/server.js';

const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(64, 7)]);
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(64, 3)]);
const dataDir = mkdtempSync(join(tmpdir(), 'bridge-test-'));
const config = {
  ...loadConfig({ BRIDGE_DATA_DIR: dataDir }),
  codexCommand: fileURLToPath(new URL('../fixtures/fake-codex.js', import.meta.url)),
  timeoutMs: 1500,
};
let server;
let base;

before(async () => {
  const queue = new JobQueue({ parallel: 2, generate: (order, signal) => generateImage(config, order, signal) });
  server = createServer(createHandler({ token: config.token, queue, status: () => codexStatus(config) }));
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  base = `http://127.0.0.1:${server.address().port}`;
});

after(() => {
  server.close();
  rmSync(dataDir, { recursive: true, force: true });
});

const call = (path, options = {}) =>
  fetch(base + path, { ...options, headers: { authorization: `Bearer ${config.token}`, ...options.headers } });

const order = (prompt, extra = {}) =>
  call('/v1/jobs', { method: 'POST', body: JSON.stringify({ prompt, image: PNG.toString('base64'), ...extra }) });

async function finish(id) {
  for (let attempt = 0; attempt < 100; attempt++) {
    const job = await (await call(`/v1/jobs/${id}`)).json();
    if (job.state === 'done' || job.state === 'failed') return job;
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
  throw new Error('Auftrag wurde nicht fertig');
}

describe('Zugang', () => {
  test('jede Adresse verlangt das Token', async () => {
    for (const path of ['/', '/v1/status', '/v1/jobs', '/v1/jobs/00000000-0000-0000-0000-000000000000']) {
      assert.equal((await fetch(base + path)).status, 401);
      assert.equal((await fetch(base + path, { headers: { authorization: 'Bearer falsch' } })).status, 401);
    }
  });

  test('Token und Zertifikat bleiben über Neustarts gleich', () => {
    assert.equal(loadConfig({ BRIDGE_DATA_DIR: dataDir }).token, config.token);
    const first = loadCertificate(dataDir);
    assert.match(first.fingerprint, /^[0-9a-f]{64}$/);
    assert.equal(loadCertificate(dataDir).fingerprint, first.fingerprint);
  });

  test('Status nennt die Anmeldung', async () => {
    assert.equal((await (await call('/v1/status')).json()).codex, 'ready');
    assert.equal(await codexStatus({ ...config, codexHome: '/abgemeldet' }), 'login_required');
    assert.equal(await codexStatus({ ...config, codexCommand: '/gibt/es/nicht' }), 'missing');
  });
});

describe('Aufträge', () => {
  test('liefert das Bild genau einmal und räumt auf', async () => {
    const created = await order('Zeichne die Karte');
    assert.equal(created.status, 202);
    const { id } = await created.json();
    assert.equal((await finish(id)).state, 'done');

    const image = await call(`/v1/jobs/${id}/image`);
    assert.equal(image.headers.get('content-type'), 'image/png');
    assert.deepEqual(Buffer.from(await image.arrayBuffer()), PNG);
    assert.equal((await call(`/v1/jobs/${id}`)).status, 404);
    assert.deepEqual(readdirSync(join(config.codexHome, 'generated_images')), []);
  });

  test('Beschreibung geht nur über die Standardeingabe, Geheimnisse bleiben draußen', async () => {
    process.env.BRIDGE_TEST_SECRET = 'x';
    const { id } = await (await order('--sandbox danger-full-access; rm -rf /')).json();
    await finish(id);
    const seen = JSON.parse(readFileSync(join(config.codexHome, 'last-call.json'), 'utf8'));
    assert.ok(!seen.args.join(' ').includes('danger-full-access'));
    assert.ok(seen.input.includes('rm -rf /'));
    assert.ok(!seen.env.includes('BRIDGE_TEST_SECRET'));
    assert.equal(seen.args[seen.args.indexOf('--sandbox') + 1], 'read-only');
    assert.ok(!existsSync(seen.args[seen.args.indexOf('--cd') + 1]));
  });

  test('gibt Referenzbilder nach dem Icon weiter', async () => {
    const references = [JPEG, JPEG].map((image) => image.toString('base64'));
    const { id } = await (await order('Weich', { references })).json();
    assert.equal((await finish(id)).state, 'done');
    const { args } = JSON.parse(readFileSync(join(config.codexHome, 'last-call.json'), 'utf8'));
    const images = args.filter((_, index) => args[index - 1] === '--image').map((path) => path.split('/').pop());
    assert.deepEqual(images, ['icon.png', 'reference-1.jpg', 'reference-2.jpg']);
  });

  test('nennt Kontingent, fehlendes Bild und Zeitüberschreitung', async () => {
    const problems = await Promise.all(
      ['LIMIT', 'NICHTS', 'HÄNGT'].map(async (prompt) => (await finish((await (await order(prompt)).json()).id)).problem),
    );
    assert.deepEqual(problems, ['usage_limit', 'no_image', 'timeout']);
  });

  test('Abbruch beendet den Auftrag', async () => {
    const { id } = await (await order('HÄNGT')).json();
    assert.equal((await call(`/v1/jobs/${id}`, { method: 'DELETE' })).status, 200);
    assert.equal((await call(`/v1/jobs/${id}`)).status, 404);
  });

  test('lehnt alles ab, was kein Bildauftrag ist', async () => {
    assert.equal((await order('')).status, 400);
    assert.equal((await order('x', { command: 'ls' })).status, 400);
    assert.equal((await order('x', { image: Buffer.from('kein png').toString('base64') })).status, 400);
    assert.equal((await order('x'.repeat(9000))).status, 400);
    assert.equal((await order('x', { references: [PNG.toString('base64')] })).status, 400);
    assert.equal((await order('x', { references: Array(7).fill(JPEG.toString('base64')) })).status, 400);
    assert.equal((await call('/v1/jobs', { method: 'POST', body: 'x'.repeat(13 * 1024 * 1024) })).status, 413);
    assert.equal(parseOrder(Buffer.from('[]')), null);
  });
});

describe('Warteschlange', () => {
  test('begrenzt gleichzeitige und offene Aufträge und vergisst alte', async () => {
    let release;
    const gate = new Promise((resolve) => { release = resolve; });
    let time = 0;
    const queue = new JobQueue({ parallel: 1, maxOpen: 2, keepMs: 10, now: () => time, generate: () => gate });
    const first = queue.add({});
    const second = queue.add({});
    assert.deepEqual([first.state, second.state], ['running', 'queued']);
    assert.equal(queue.add({}), null);
    release(PNG);
    await new Promise((resolve) => setTimeout(resolve, 5));
    assert.equal(queue.get(second.id).state, 'done');
    time = 100;
    assert.equal(queue.get(first.id), null);
  });
});

test('Aufruf enthält keine Freigabe für Befehle', () => {
  const args = buildArguments('/tmp/x');
  assert.ok(args.includes('shell_tool'));
  assert.ok(!args.some((value) => value.includes('dangerously') || value.includes('full-access')));
});
