import { createHash, timingSafeEqual } from 'node:crypto';
import { isJpeg, isPng } from './codex.js';

const MAX_BODY_BYTES = 12 * 1024 * 1024;
const MAX_REFERENCES = 6;
const MAX_PROMPT_CHARS = 8_000;
const BASE64 = /^[A-Za-z0-9+/]+={0,2}$/;
const JOB_PATH = /^\/v1\/jobs\/([0-9a-f-]{36})(\/image)?$/;

const digest = (value) => createHash('sha256').update(value).digest();

/** Vergleicht Hashwerte, damit weder Länge noch Inhalt des Tokens über die Antwortzeit sichtbar werden. */
function isAuthorized(request, expected) {
  const header = request.headers.authorization ?? '';
  return header.startsWith('Bearer ') && timingSafeEqual(digest(header.slice(7)), expected);
}

function send(response, status, body) {
  response.writeHead(status, { 'content-type': 'application/json', 'cache-control': 'no-store' });
  response.end(JSON.stringify(body));
}

function readBody(request) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    request.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(Object.assign(new Error('too large'), { status: 413 }));
        request.pause();
        return;
      }
      chunks.push(chunk);
    });
    request.on('end', () => resolve(Buffer.concat(chunks)));
    request.on('error', reject);
  });
}

function decodeImage(value, accepts) {
  if (typeof value !== 'string' || !BASE64.test(value)) return null;
  const data = Buffer.from(value, 'base64');
  return accepts(data) ? data : null;
}

/** Nimmt eine Beschreibung, ein Icon und optionale Referenzbilder an. Alles andere im Auftrag ist ein Fehler. */
export function parseOrder(body) {
  let order;
  try {
    order = JSON.parse(body.toString('utf8'));
  } catch {
    return null;
  }
  if (order === null || typeof order !== 'object' || Array.isArray(order)) return null;
  if (Object.keys(order).some((name) => !['prompt', 'image', 'references'].includes(name))) return null;
  const { prompt, references = [] } = order;
  if (typeof prompt !== 'string' || prompt.trim() === '' || prompt.length > MAX_PROMPT_CHARS) return null;
  if (!Array.isArray(references) || references.length > MAX_REFERENCES) return null;
  const image = decodeImage(order.image, isPng);
  const looks = references.map((value) => decodeImage(value, isJpeg));
  return image && looks.every(Boolean) ? { prompt, image, references: looks } : null;
}

export function createHandler({ token, queue, status }) {
  const expected = digest(token);

  return async function handle(request, response) {
    try {
      if (!isAuthorized(request, expected)) return send(response, 401, { error: 'unauthorized' });
      const { pathname } = new URL(request.url, 'https://bridge');

      if (request.method === 'GET' && pathname === '/v1/status') {
        return send(response, 200, { version: 1, codex: await status(), parallel: queue.parallel, open: queue.open });
      }
      if (request.method === 'POST' && pathname === '/v1/jobs') {
        const order = parseOrder(await readBody(request));
        if (!order) return send(response, 400, { error: 'invalid_order' });
        const job = queue.add(order);
        if (!job) {
          response.setHeader('retry-after', '20');
          return send(response, 429, { error: 'queue_full' });
        }
        return send(response, 202, { id: job.id, state: job.state });
      }

      const match = JOB_PATH.exec(pathname);
      const job = match && queue.get(match[1]);
      if (!job) return send(response, 404, { error: 'not_found' });
      if (request.method === 'DELETE' && !match[2]) {
        queue.remove(job.id);
        return send(response, 200, { id: job.id });
      }
      if (request.method === 'GET' && !match[2]) {
        return send(response, 200, { id: job.id, state: job.state, problem: job.problem });
      }
      if (request.method === 'GET' && job.state === 'done') {
        response.writeHead(200, { 'content-type': 'image/png', 'cache-control': 'no-store' });
        response.end(job.image);
        queue.remove(job.id);
        return undefined;
      }
      return send(response, 404, { error: 'not_found' });
    } catch (error) {
      if (!response.headersSent) send(response, error.status ?? 500, { error: 'failed' });
      return undefined;
    }
  };
}
