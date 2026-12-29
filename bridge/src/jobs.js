import { randomUUID } from 'node:crypto';

/** Hält Aufträge im Speicher und führt höchstens `parallel` davon gleichzeitig aus. */
export class JobQueue {
  #jobs = new Map();
  #waiting = [];
  #running = 0;

  constructor({ parallel, generate, maxOpen = 40, keepMs = 15 * 60_000, now = Date.now }) {
    this.parallel = parallel;
    this.generate = generate;
    this.maxOpen = maxOpen;
    this.keepMs = keepMs;
    this.now = now;
  }

  get open() {
    return this.#waiting.length + this.#running;
  }

  /** Liefert `null`, wenn zu viele Aufträge offen sind. */
  add(order) {
    this.#sweep();
    if (this.open >= this.maxOpen) return null;
    const job = { id: randomUUID(), state: 'queued', order, abort: new AbortController(), image: null, finishedAt: null };
    this.#jobs.set(job.id, job);
    this.#waiting.push(job);
    this.#advance();
    return job;
  }

  get(id) {
    this.#sweep();
    return this.#jobs.get(id) ?? null;
  }

  remove(id) {
    const job = this.#jobs.get(id);
    if (!job) return false;
    job.abort.abort();
    this.#waiting = this.#waiting.filter((other) => other !== job);
    this.#jobs.delete(id);
    return true;
  }

  #advance() {
    while (this.#running < this.parallel && this.#waiting.length > 0) this.#start(this.#waiting.shift());
  }

  async #start(job) {
    this.#running++;
    job.state = 'running';
    try {
      job.image = await this.generate(job.order, job.abort.signal);
      job.state = 'done';
    } catch (error) {
      job.state = 'failed';
      job.problem = error.problem ?? 'codex_failed';
    } finally {
      job.order = null;
      job.finishedAt = this.now();
      this.#running--;
      this.#advance();
    }
  }

  #sweep() {
    for (const job of this.#jobs.values()) {
      if (job.finishedAt !== null && this.now() - job.finishedAt > this.keepMs) this.#jobs.delete(job.id);
    }
  }
}
