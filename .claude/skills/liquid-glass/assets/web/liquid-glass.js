/**
 * Liquid Glass fürs Web: Lichtbrechung am Rand, federnde Verformung und ein Tropfen zum Ziehen.
 * Keine Abhängigkeiten. `liquidGlass(document)` belebt alles mit data-lg, siehe references/web.md.
 */

/** Dieselben Federn wie in der Android-Fassung: Dämpfung und Steifigkeit. */
export const springs = {
  follow: { damping: 0.9, stiffness: 1300 },
  swell: { damping: 0.7, stiffness: 700 },
  liquid: { damping: 0.58, stiffness: 300 },
};

const calm = matchMedia("(prefers-reduced-motion: reduce)");
const solid = matchMedia("(prefers-reduced-transparency: reduce)");

/** Nur Chromium wendet SVG-Filter auf den Hintergrund an. Andere Browser behalten die Unschärfe. */
const refracts = !!navigator.userAgentData?.brands?.some((brand) => brand.brand === "Chromium");

/* ---------- Federn: eine Schleife für alle, sie ruht, sobald alles steht ---------- */

const active = new Set();
let last = 0;

function tick(now) {
  // Nach einer Pause des Tabs nicht in einem Satz ans Ziel springen.
  let left = Math.min((now - last) / 1000, 1 / 20);
  last = now;
  while (left > 0) {
    const step = Math.min(left, 1 / 240);
    for (const spring of active) spring.step(step);
    left -= step;
  }
  const owners = new Set();
  for (const spring of active) {
    owners.add(spring.onChange);
    if (spring.atRest) active.delete(spring);
  }
  // Erst rechnen, dann einmal je Element schreiben.
  for (const paint of owners) paint();
  if (active.size) requestAnimationFrame(tick);
}

export class Spring {
  constructor(value, onChange) {
    this.value = this.target = value;
    this.velocity = 0;
    this.onChange = onChange;
    this.kind = springs.liquid;
  }

  /** Lenkt mitten in der Bewegung um und behält dabei das Tempo. */
  to(target, kind = springs.liquid) {
    this.target = target;
    this.kind = kind;
    if (calm.matches) {
      this.value = target;
      this.velocity = 0;
      this.onChange();
      return;
    }
    if (!active.size) {
      last = performance.now();
      requestAnimationFrame(tick);
    }
    active.add(this);
  }

  step(dt) {
    const { damping, stiffness } = this.kind;
    this.velocity += (stiffness * (this.target - this.value) - 2 * damping * Math.sqrt(stiffness) * this.velocity) * dt;
    this.value += this.velocity * dt;
  }

  get atRest() {
    if (Math.abs(this.velocity) > 0.01 || Math.abs(this.target - this.value) > 0.001) return false;
    this.value = this.target;
    this.velocity = 0;
    return true;
  }
}

/* ---------- Lichtbrechung ---------- */

const NS = "http://www.w3.org/2000/svg";
let defs;
let serial = 0;

/** Ablenkung eines senkrechten Blicks an einer Stelle der Wölbung (Snellius). [u] läuft von 0 (flache Mitte) bis 1 (Kante). */
function bend(u) {
  const rest = 1 - u ** 4;
  const slope = u ** 3 / rest ** 0.75;
  const nz = 1 / Math.hypot(1, slope);
  const eta = 1 / 1.5;
  const k = Math.sqrt(1 - eta * eta * (1 - nz * nz)) - eta * nz;
  return (k * slope * nz * rest ** 0.25) / (eta + k * nz);
}

const strongest = Math.max(...Array.from({ length: 100 }, (_, step) => bend(step / 100)));

/**
 * Verschiebungskarte für ein abgerundetes Rechteck. Rot steht für x, Grün für y.
 * Nur der Rand bricht, die Mitte ist flach. Das Profil dazwischen läuft ohne Knick aus.
 */
function lensMap(width, height, radius, depth) {
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const context = canvas.getContext("2d");
  const image = context.createImageData(width, height);
  const r = Math.min(radius, width / 2, height / 2);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const px = x + 0.5 - width / 2;
      const py = y + 0.5 - height / 2;
      const qx = Math.abs(px) - width / 2 + r;
      const qy = Math.abs(py) - height / 2 + r;
      const corner = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
      const inside = r - corner - Math.min(Math.max(qx, qy), 0);
      let nx = 0;
      let ny = 0;
      if (qx > 0 && qy > 0) {
        nx = (qx / (corner || 1)) * Math.sign(px);
        ny = (qy / (corner || 1)) * Math.sign(py);
      } else if (qx > qy) nx = Math.sign(px);
      else ny = Math.sign(py);
      const shift = bend(Math.min(Math.max(1 - inside / depth, 0), 0.995)) / strongest;
      const at = (y * width + x) * 4;
      image.data[at] = 127.5 - nx * shift * 127.5;
      image.data[at + 1] = 127.5 - ny * shift * 127.5;
      image.data[at + 2] = 128;
      image.data[at + 3] = 255;
    }
  }
  context.putImageData(image, 0, 0);
  return canvas.toDataURL();
}

function make(name, attributes, parent) {
  const node = document.createElementNS(NS, name);
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  parent.append(node);
  return node;
}

/** Legt einen Filter an und passt ihn an die Größe des Elements an. */
function lens(element, { blur, depth, amount, dispersion }) {
  if (!refracts || solid.matches) return;
  defs ??= make("svg", { width: 0, height: 0, style: "position:absolute", "aria-hidden": "true" }, document.body);
  const id = `lg-lens-${++serial}`;
  let known = "";
  const build = () => {
    const width = Math.round(element.offsetWidth);
    const height = Math.round(element.offsetHeight);
    const key = `${width}x${height}`;
    if (!width || !height || key === known) return;
    known = key;
    document.getElementById(id)?.remove();
    const radius = parseFloat(getComputedStyle(element).borderTopLeftRadius) || 0;
    const filter = make("filter", { id, x: 0, y: 0, width, height, filterUnits: "userSpaceOnUse", primitiveUnits: "userSpaceOnUse", "color-interpolation-filters": "sRGB" }, defs);
    make("feGaussianBlur", { in: "SourceGraphic", stdDeviation: blur, result: "soft", edgeMode: "duplicate" }, filter);
    make("feImage", { href: lensMap(width, height, radius, depth), x: 0, y: 0, width, height, preserveAspectRatio: "none", result: "map" }, filter);
    const shift = (scale, result) => make("feDisplacementMap", { in: "soft", in2: "map", scale, xChannelSelector: "R", yChannelSelector: "G", result }, filter);
    if (dispersion) {
      // Rot bricht schwächer als Blau, daraus entstehen feine Farbsäume.
      const only = { r: "1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 1 0", g: "0 0 0 0 0 0 1 0 0 0 0 0 0 0 0 0 0 0 1 0", b: "0 0 0 0 0 0 0 0 0 0 0 0 1 0 0 0 0 0 1 0" };
      Object.entries(only).forEach(([channel, values], index) => {
        shift(amount * 2 * (1 + (index - 1) * dispersion), `bent-${channel}`);
        make("feColorMatrix", { in: `bent-${channel}`, values, result: channel }, filter);
      });
      make("feBlend", { in: "r", in2: "g", mode: "screen", result: "rg" }, filter);
      make("feBlend", { in: "rg", in2: "b", mode: "screen" }, filter);
    } else shift(amount * 2, "bent");
    element.style.backdropFilter = `url(#${id}) saturate(1.5)`;
  };
  new ResizeObserver(build).observe(element);
  build();
}

/* ---------- Glasfläche ---------- */

const weights = {
  control: { blur: 1.5, depth: 16, amount: 20, swell: 7, dispersion: 0.1 },
  bar: { blur: 2.5, depth: 24, amount: 28, swell: 5, dispersion: 0.1 },
  sheet: { blur: 20, depth: 26, amount: 25, swell: 0, dispersion: 0 },
  droplet: { blur: 0.4, depth: 14, amount: 9, dispersion: 0.1 },
};

/** Macht aus einem Element eine Glasfläche, die auf Berührung reagiert. */
export function glass(element, weight = "control") {
  if (element.querySelector(":scope > .lg-body")) return;
  const { swell, ...optics } = weights[weight];
  element.classList.add("lg");
  if (weight !== "control") element.classList.add(`lg-${weight}`);
  const body = document.createElement("span");
  body.className = "lg-body";
  body.ariaHidden = "true";
  element.prepend(body);
  lens(body, optics);
  if (!swell) return;

  const paint = () => {
    const width = element.offsetWidth;
    const height = element.offsetHeight;
    const narrow = Math.min(width, height) || 1;
    // Weit gezogen gibt das Glas immer weniger nach.
    const x = Math.tanh(pullX.value / (narrow * 2.4));
    const y = Math.tanh(pullY.value / (narrow * 2.4));
    // Was die Fläche in die Länge gewinnt, verliert sie quer.
    const stretch = (0.16 * narrow) / Math.max(width, height, 1);
    const grow = swell * press.value;
    const scaleX = 1 + grow / width + (Math.abs(x) - Math.abs(y) * 0.6) * stretch;
    const scaleY = 1 + grow / height + (Math.abs(y) - Math.abs(x) * 0.6) * stretch;
    element.style.transform = `translate(${x * narrow * 0.16}px, ${y * narrow * 0.16}px) scale(${scaleX}, ${scaleY})`;
  };
  const press = new Spring(0, paint);
  const pullX = new Spring(0, paint);
  const pullY = new Spring(0, paint);
  element.addEventListener("pointerdown", (event) => {
    if (element.disabled) return;
    const start = { x: event.clientX, y: event.clientY };
    press.to(1, springs.swell);
    const move = (next) => {
      if (next.pointerId !== event.pointerId) return;
      if (calm.matches) return;
      pullX.to(next.clientX - start.x, springs.follow);
      pullY.to(next.clientY - start.y, springs.follow);
    };
    const end = (next) => {
      if (next.pointerId !== event.pointerId) return;
      removeEventListener("pointermove", move);
      removeEventListener("pointerup", end);
      removeEventListener("pointercancel", end);
      press.to(0);
      pullX.to(0);
      pullY.to(0);
    };
    addEventListener("pointermove", move);
    addEventListener("pointerup", end);
    addEventListener("pointercancel", end);
  });
}

/* ---------- Tropfen ---------- */

/** Bewegung eines Tropfens: Lage in Einheiten der Spur, dazu Anheben und Dehnung. */
function droplet(node, start, pace, growX, growY, place) {
  const paint = () => {
    const lift = calm.matches ? 0 : Math.max(hold.value, Math.min(Math.abs(at.value - at.target) * 1.6, 0.85));
    const stretch = calm.matches ? 0 : Math.min(Math.abs(at.velocity) / pace, 1);
    place(at.value);
    node.style.setProperty("--lg-lift", Math.min(Math.max(lift, 0), 1).toFixed(3));
    node.style.transform = `translateX(${node.offset}px) scale(${1 + growX * lift + 0.22 * stretch}, ${1 + growY * lift - 0.16 * stretch})`;
  };
  const at = new Spring(start, paint);
  const hold = new Spring(0, paint);
  return { at, hold, paint };
}

/** Verfolgt waagerechtes Ziehen. Senkrechtes Scrollen bleibt der Seite. */
function drag(element, { start, move, end }) {
  let suppress = false;
  element.addEventListener("pointerdown", (event) => {
    if (event.button) return;
    let dragging = false;
    start(event);
    const follow = (next) => {
      if (next.pointerId !== event.pointerId) return;
      if (!dragging && Math.abs(next.clientX - event.clientX) < 6) return;
      dragging = true;
      move(next, event);
    };
    const stop = (next) => {
      if (next.pointerId !== event.pointerId) return;
      removeEventListener("pointermove", follow);
      removeEventListener("pointerup", stop);
      removeEventListener("pointercancel", stop);
      suppress = dragging;
      setTimeout(() => (suppress = false));
      end(dragging);
    };
    addEventListener("pointermove", follow);
    addEventListener("pointerup", stop);
    addEventListener("pointercancel", stop);
  });
  // Nach dem Ziehen löst der Browser noch einen Klick aus, der die Auswahl gleich wieder ändern würde.
  element.addEventListener("click", (event) => {
    if (!suppress) return;
    event.stopPropagation();
    event.preventDefault();
  }, true);
}

/**
 * Leiste oder Umschalter mit wanderndem Tropfen. Kinder sind Knöpfe, der gewählte trägt aria-selected oder aria-checked.
 * Meldet jede Auswahl als Ereignis `lg-select` mit detail.index.
 */
export function track(element) {
  glass(element, "bar");
  element.classList.add("lg-track");
  const items = [...element.querySelectorAll(":scope > button")];
  const mark = element.getAttribute("role") === "tablist" ? "aria-selected" : "aria-checked";
  const node = document.createElement("span");
  node.className = "lg-droplet";
  node.ariaHidden = "true";
  // Der Tropfen zeigt eine zweite Fassung der Einträge in der Akzentfarbe, verschoben um seine eigene Lage.
  const view = document.createElement("span");
  view.className = "lg-window";
  const copy = document.createElement("span");
  copy.className = "lg-copy";
  for (const item of items) {
    const twin = document.createElement("span");
    twin.append(...[...item.childNodes].map((child) => child.cloneNode(true)));
    copy.append(twin);
  }
  view.append(copy);
  node.append(view);
  element.append(node);

  let selected = Math.max(items.findIndex((item) => item.getAttribute(mark) === "true"), 0);
  let cell = 1;
  const move = droplet(node, selected, 14, 0.1, 0.24, (at) => {
    node.offset = at * cell;
    copy.style.transform = `translateX(${-at * cell}px)`;
    // Unter dem Tropfen verschwinden die Einträge in Ruhefarbe. So bleibt er durchsichtig, ohne dass Schrift doppelt steht.
    items.forEach((item, index) => {
      const from = (at - index) * cell;
      const covered = from < cell && from > -cell;
      const mask = covered ? `linear-gradient(90deg, #000 ${from}px, transparent 0 ${from + cell}px, #000 0)` : "";
      item.style.maskImage = item.style.webkitMaskImage = mask;
    });
  });
  const measure = () => {
    cell = items[0].offsetWidth;
    node.style.width = `${cell}px`;
    copy.style.width = `${cell * items.length}px`;
    move.paint();
  };
  new ResizeObserver(measure).observe(element);
  measure();
  // Auch in Ruhe ein eigenes Stück Glas: Er bricht die Leiste, auf der er liegt.
  lens(view, weights.droplet);

  const select = (index, notify = true) => {
    move.at.to(index);
    if (index === selected) return;
    selected = index;
    items.forEach((item, position) => {
      item.setAttribute(mark, position === index);
      item.tabIndex = position === index ? 0 : -1;
    });
    if (notify) element.dispatchEvent(new CustomEvent("lg-select", { bubbles: true, detail: { index } }));
  };
  items.forEach((item, index) => {
    item.tabIndex = index === selected ? 0 : -1;
    item.addEventListener("click", () => select(index));
  });
  element.addEventListener("keydown", (event) => {
    const step = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
    if (!step) return;
    event.preventDefault();
    const next = (selected + step + items.length) % items.length;
    select(next);
    items[next].focus();
  });
  const cellAt = (event) => {
    const box = element.getBoundingClientRect();
    return Math.min(Math.max((event.clientX - box.left - 5) / cell - 0.5, 0), items.length - 1);
  };
  drag(element, {
    start: (event) => Math.abs(cellAt(event) - move.at.value) < 0.6 && move.hold.to(1, springs.swell),
    move: (event) => {
      move.hold.to(1, springs.swell);
      move.at.to(cellAt(event), springs.follow);
    },
    end: (dragged) => {
      move.hold.to(0);
      if (dragged) select(Math.round(move.at.target));
    },
  });
  return { select };
}

/** Schalter: ein Knopf mit role="switch". Meldet Änderungen als `lg-change` mit detail.checked. */
export function toggle(element) {
  element.classList.add("lg-switch");
  const node = document.createElement("span");
  node.className = "lg-droplet";
  element.append(node);
  let on = element.getAttribute("aria-checked") === "true";
  const travel = 20;
  const move = droplet(node, on ? 1 : 0, 9, 0.36, 0.42, (at) => {
    node.offset = at * travel;
    element.style.setProperty("--lg-at", Math.min(Math.max(at, 0), 1).toFixed(3));
  });
  move.paint();
  const set = (next) => {
    move.at.to(next ? 1 : 0);
    if (next === on) return;
    on = next;
    element.setAttribute("aria-checked", on);
    element.dispatchEvent(new CustomEvent("lg-change", { bubbles: true, detail: { checked: on } }));
  };
  element.addEventListener("click", () => set(!on));
  let from = 0;
  drag(element, {
    start: () => {
      from = move.at.target;
      move.hold.to(1, springs.swell);
    },
    move: (event, down) => move.at.to(Math.min(Math.max(from + (event.clientX - down.clientX) / travel, 0), 1), springs.follow),
    end: (dragged) => {
      move.hold.to(0);
      if (dragged) set(move.at.target > 0.5);
    },
  });
}

/** Belebt alle Elemente mit data-lg unterhalb von [root]. */
export function liquidGlass(root = document) {
  root.querySelectorAll('[data-lg="bar"]').forEach((node) => glass(node, "bar"));
  root.querySelectorAll('[data-lg="sheet"]').forEach((node) => glass(node, "sheet"));
  root.querySelectorAll('[data-lg="control"]').forEach((node) => glass(node));
  root.querySelectorAll('[data-lg="track"]').forEach(track);
  root.querySelectorAll('[data-lg="switch"]').forEach(toggle);
}
