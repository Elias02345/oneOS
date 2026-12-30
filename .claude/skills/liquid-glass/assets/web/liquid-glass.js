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
 * Nur der Rand bricht, die Mitte ist flach und vergrößert höchstens um [zoom]. Das Profil dazwischen läuft ohne Knick aus.
 * Mit negativem [amount] zieht der Rand herein, was neben dem Glas liegt. Dafür ragt das Element um [pad] über die Form hinaus.
 * Liefert dazu die größte Verschiebung in Pixeln, auf die sich die Farbwerte beziehen.
 */
function lensMap(width, height, radius, { depth, amount, zoom = 1, pad = 0 }) {
  const canvas = document.createElement("canvas");
  // Ein Punkt je CSS-Pixel genügt, dazwischen glättet der Browser. Feinere Karten kosten ein Vielfaches,
  // weil er sie bei jedem Bild neu auspackt.
  canvas.width = width;
  canvas.height = height;
  const context = canvas.getContext("2d");
  const image = context.createImageData(canvas.width, canvas.height);
  const halfX = width / 2 - pad;
  const halfY = height / 2 - pad;
  const r = Math.min(radius, halfX, halfY);
  const pull = 1 - 1 / zoom;
  const reach = Math.abs(amount) + pull * Math.max(width, height) / 2;
  for (let y = 0; y < canvas.height; y++) {
    for (let x = 0; x < canvas.width; x++) {
      const px = x + 0.5 - width / 2;
      const py = y + 0.5 - height / 2;
      const qx = Math.abs(px) - halfX + r;
      const qy = Math.abs(py) - halfY + r;
      const corner = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
      const inside = r - corner - Math.min(Math.max(qx, qy), 0);
      let nx = 0;
      let ny = 0;
      if (qx > 0 && qy > 0) {
        nx = (qx / (corner || 1)) * Math.sign(px);
        ny = (qy / (corner || 1)) * Math.sign(py);
      } else if (qx > qy) nx = Math.sign(px);
      else ny = Math.sign(py);
      const shift = (bend(Math.min(Math.max(1 - inside / depth, 0), 0.995)) / strongest) * amount;
      const at = (y * canvas.width + x) * 4;
      image.data[at] = 127.5 - ((nx * shift + px * pull) / reach) * 127.5;
      image.data[at + 1] = 127.5 - ((ny * shift + py * pull) / reach) * 127.5;
      image.data[at + 2] = 128;
      image.data[at + 3] = 255;
    }
  }
  context.putImageData(image, 0, 0);
  return { href: canvas.toDataURL(), reach };
}

function make(name, attributes, parent) {
  const node = document.createElementNS(NS, name);
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  parent.append(node);
  return node;
}

/**
 * Legt einen Filter an und passt ihn an die Größe des Elements an.
 * Liefert eine Funktion, die seine Stärke zwischen 0 und 1 einstellt. Bei 0 ist er ganz aus und kostet nichts.
 */
function lens(element, optics) {
  if (!refracts || solid.matches) return () => {};
  const { blur, dispersion, saturate = 1.5, crisp } = optics;
  defs ??= make("svg", { width: 0, height: 0, style: "position:absolute", "aria-hidden": "true" }, document.body);
  const id = `lg-lens-${++serial}`;
  let known = "";
  let strength = 1;
  const look = `url(#${id})${saturate === 1 ? "" : ` saturate(${saturate})`}`;
  let reach = 0;
  let bends = [];
  const apply = () => {
    for (const [node, share] of bends) node.setAttribute("scale", (2 * reach * share * strength).toFixed(1));
  };
  const build = () => {
    const width = Math.round(element.offsetWidth);
    const height = Math.round(element.offsetHeight);
    const key = `${width}x${height}`;
    if (!width || !height || key === known) return;
    known = key;
    document.getElementById(id)?.remove();
    const radius = parseFloat(getComputedStyle(element).borderTopLeftRadius) || 0;
    const filter = make("filter", { id, x: 0, y: 0, width, height, filterUnits: "userSpaceOnUse", primitiveUnits: "userSpaceOnUse", "color-interpolation-filters": "sRGB" }, defs);
    if (blur) make("feGaussianBlur", { in: "SourceGraphic", stdDeviation: blur, result: "soft", edgeMode: "duplicate" }, filter);
    const map = lensMap(width, height, radius, optics);
    reach = map.reach;
    make("feImage", { href: map.href, x: 0, y: 0, width, height, preserveAspectRatio: "none", result: "map" }, filter);
    const shift = (share, result) => {
      const node = make("feDisplacementMap", { in: blur ? "soft" : "SourceGraphic", in2: "map", xChannelSelector: "R", yChannelSelector: "G", result }, filter);
      return [node, share];
    };
    if (dispersion) {
      // Rot bricht schwächer als Blau, daraus entstehen feine Farbsäume.
      const only = { r: "1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 1 0", g: "0 0 0 0 0 0 1 0 0 0 0 0 0 0 0 0 0 0 1 0", b: "0 0 0 0 0 0 0 0 0 0 0 0 1 0 0 0 0 0 1 0" };
      bends = Object.entries(only).map(([channel, values], index) => {
        const bent = shift(1 + (index - 1) * dispersion, `bent-${channel}`);
        make("feColorMatrix", { in: `bent-${channel}`, values, result: channel }, filter);
        return bent;
      });
      make("feBlend", { in: "r", in2: "g", mode: "screen", result: "rg" }, filter);
      make("feBlend", { in: "rg", in2: "b", mode: "screen", result: "all" }, filter);
      // Beim Verformen überspringt der Browser Bildpunkte. Ein knapper Bildpunkt Unschärfe nimmt scharfen Kanten die Treppen.
      if (crisp) make("feGaussianBlur", { in: "all", stdDeviation: 0.8 / devicePixelRatio }, filter);
    } else bends = [shift(1, "bent")];
    apply();
    element.style.backdropFilter = strength ? look : "none";
  };
  new ResizeObserver(build).observe(element);
  build();
  return (next) => {
    const wanted = next < 0.02 ? 0 : next;
    if (wanted === strength || (wanted && Math.abs(wanted - strength) < 0.02)) return;
    if (!wanted !== !strength) element.style.backdropFilter = wanted ? look : "none";
    strength = wanted;
    if (strength) apply();
  };
}

/* ---------- Glasfläche ---------- */

const weights = {
  control: { pad: 4, blur: 1.5, depth: 16, amount: 20, swell: 7, dispersion: 0.14 },
  bar: { pad: 4, blur: 2.5, depth: 24, amount: 28, swell: 5, dispersion: 0.14 },
  sheet: { pad: 4, blur: 20, depth: 26, amount: 25, swell: 0, dispersion: 0 },
  // Fast ohne Unschärfe: Durch den Tropfen sieht man scharf, nur verformt. Sein Rand zieht herein, was neben ihm liegt.
  // So wird Schrift gestaucht statt gespiegelt, und die Kante der Leiste läuft sichtbar gebogen durch ihn hindurch.
  droplet: { crisp: true, blur: 0, depth: 20, amount: -9, zoom: 1.08, pad: 12, dispersion: 0.22, saturate: 1 },
  knob: { crisp: true, blur: 0, depth: 12, amount: -8, pad: 10, dispersion: 0.2, saturate: 1 },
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

/**
 * Tropfen mit Lage in Einheiten der Spur, dazu Anheben und Dehnung. Er besteht nur aus Glas:
 * Alles, was man in ihm sieht, liegt unter ihm und wird deshalb mitgebrochen. Die Linse läuft nur, solange er sich abhebt.
 */
function droplet(parent, optics, { start, pace, growX, growY, place }) {
  const node = document.createElement("span");
  node.className = "lg-droplet";
  node.ariaHidden = "true";
  const view = document.createElement("span");
  view.className = "lg-window";
  node.append(view);
  parent.append(node);
  let strength = () => {};
  const paint = () => {
    const lift = calm.matches ? 0 : Math.max(hold.value, Math.min(Math.abs(at.value - at.target) * 1.6, 0.85));
    const stretch = calm.matches ? 0 : Math.min(Math.abs(at.velocity) / pace, 1);
    const scaleX = 1 + growX * lift + 0.22 * stretch;
    const scaleY = 1 + growY * lift - 0.16 * stretch;
    const offset = place(at.value, scaleX, scaleY);
    const shown = Math.min(Math.max(lift, 0), 1);
    parent.style.setProperty("--lg-lift", shown.toFixed(3));
    node.style.transform = `translateX(${offset}px) scale(${scaleX}, ${scaleY})`;
    strength(shown);
  };
  const at = new Spring(start, paint);
  const hold = new Spring(0, paint);
  // Erst nach dem Platzieren, denn die Linse richtet sich nach der Größe.
  const ready = () => {
    paint();
    strength = lens(view, optics);
    paint();
  };
  return { node, at, hold, paint, ready };
}

/** Umriss eines Tropfens als Pfad, mit [ground] davor als Loch in einer großen Fläche. */
function outline(left, top, width, height, ground = "") {
  const r = Math.min(width, height) / 2;
  return `path(evenodd, "${ground}M${left + r} ${top}h${width - 2 * r}a${r} ${r} 0 0 1 0 ${2 * r}h${2 * r - width}a${r} ${r} 0 0 1 0 ${-2 * r}z")`;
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
  // Zweite Fassung der Einträge in der Akzentfarbe. Sie liegt unter dem Tropfen und ist nur dort zu sehen, wo er gerade ist.
  const copy = document.createElement("span");
  copy.className = "lg-copy";
  copy.ariaHidden = "true";
  for (const item of items) {
    const twin = document.createElement("span");
    twin.append(...[...item.childNodes].map((child) => child.cloneNode(true)));
    copy.append(twin);
  }
  element.append(copy);

  let selected = Math.max(items.findIndex((item) => item.getAttribute(mark) === "true"), 0);
  let cell = 1;
  let height = 1;
  const move = droplet(element, weights.droplet, {
    start: selected,
    pace: 14,
    growX: 0.34,
    growY: 0.44,
    place: (at, scaleX, scaleY) => {
      const width = cell * scaleX;
      const tall = height * scaleY;
      const left = (at + 0.5) * cell - width / 2;
      const top = (height - tall) / 2;
      copy.style.clipPath = outline(left, top, width, tall);
      // In Ruhefarbe fehlen die Einträge unter dem Tropfen, sonst stünde alles doppelt da.
      items.forEach((item, index) => {
        const from = left - index * cell;
        const covered = from < cell && from + width > 0;
        item.style.clipPath = covered ? outline(from, top, width, tall, "M-99-99h999v999h-999z") : "";
      });
      return at * cell;
    },
  });
  const measure = () => {
    cell = items[0].offsetWidth;
    height = items[0].offsetHeight;
    move.node.style.width = `${cell}px`;
    move.paint();
  };
  new ResizeObserver(measure).observe(element);
  measure();
  move.ready();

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
  // Unter dem Tropfen sind die Einträge ausgespart, dort landet das Tippen auf der Spur.
  element.addEventListener("click", (event) => event.target === element && select(Math.round(cellAt(event))));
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
  let on = element.getAttribute("aria-checked") === "true";
  const travel = 22;
  const move = droplet(element, weights.knob, {
    start: on ? 1 : 0,
    pace: 9,
    growX: 0.5,
    growY: 0.58,
    place: (at) => {
      element.style.setProperty("--lg-at", Math.min(Math.max(at, 0), 1).toFixed(3));
      return at * travel;
    },
  });
  move.ready();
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
      if (dragged) set(move.at.target > 0.5);
      // Auch beim kurzen Tippen soll man sehen, wie der Knopf als Glas über die Spur gleitet.
      setTimeout(() => move.hold.to(0), dragged ? 0 : 160);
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
