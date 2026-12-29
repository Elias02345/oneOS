#!/usr/bin/env node
// Verhält sich wie `codex exec --json` und `codex login status`, gesteuert über den Text der Beschreibung.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const args = process.argv.slice(2);
if (args[0] === 'login') process.exit(process.env.CODEX_HOME.includes('abgemeldet') ? 1 : 0);

const input = readFileSync(0, 'utf8');
const image = readFileSync(args[args.indexOf('--image') + 1]);
const emit = (event) => console.log(JSON.stringify(event));
emit({ type: 'thread.started', thread_id: `t-${process.pid}` });
if (input.includes('LIMIT')) {
  emit({ type: 'turn.failed', error: { message: "You've hit your usage limit." } });
  process.exit(1);
}
if (input.includes('HÄNGT')) await new Promise((resolve) => setTimeout(resolve, 60_000));
if (!input.includes('NICHTS')) {
  const directory = join(process.env.CODEX_HOME, 'generated_images', `t-${process.pid}`);
  mkdirSync(directory, { recursive: true });
  writeFileSync(join(directory, 'ig_1.png'), image);
}
writeFileSync(
  join(process.env.CODEX_HOME, 'last-call.json'),
  JSON.stringify({ args, input, env: Object.keys(process.env) }),
);
emit({ type: 'turn.completed', usage: {} });
