const canvas = document.getElementById("topo");
if (!canvas) throw new Error("missing topo canvas");

// "low-power" keeps laptops with two graphics chips on the integrated one: waking the big chip
// for a background heats the machine and makes other apps (a video in another window) stutter.
// No multisampling either: the shader already smooths its own lines.
const GL_OPTIONS = { powerPreference: "low-power", antialias: false, depth: false, stencil: false };
const gl =
  canvas.getContext("webgl", GL_OPTIONS) ||
  canvas.getContext("experimental-webgl", GL_OPTIONS);
if (!gl) {
  canvas.style.display = "none";
} else {
  const vs = `
    attribute vec2 aPos;
    void main() { gl_Position = vec4(aPos, 0.0, 1.0); }
  `;
  // Phones run `mediump` as 16-bit floats (max ~65504). The simplex noise below permutes values
  // up to ~289² × 34, which overflows fp16 and collapses every pixel to one flat band — the
  // "solid colour instead of the animation" bug on mobile. Ask for highp whenever the GPU has it.
  // fwidth() gives the exact width of one pixel in noise units, so line edges can be blended
  // over a single pixel. Nearly every GPU has it; older ones fall back to a fixed softness.
  const hasDerivatives = Boolean(gl.getExtension("OES_standard_derivatives"));
  const fs = `${hasDerivatives ? "#extension GL_OES_standard_derivatives : enable\n#define HAS_DERIVATIVES 1" : ""}
    #ifdef GL_FRAGMENT_PRECISION_HIGH
    precision highp float;
    #else
    precision mediump float;
    #endif
    uniform float iTime;
    uniform float uZoom;
    uniform float uBands;
    uniform float uEdgeThreshold;
    uniform float uTimeScale;
    uniform vec2 uRes;
    uniform vec4 uColor0;
    uniform vec4 uColor1;
    uniform vec4 uColor2;
    uniform vec4 uColor3;

    vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
    vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }

    float snoise3(vec3 v) {
      const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
      const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
      vec3 i = floor(v + dot(v, vec3(C.y)));
      vec3 x0 = v - i + dot(i, vec3(C.x));
      vec3 g = step(x0.yzx, x0.xyz);
      vec3 l = 1.0 - g;
      vec3 i1 = min(g.xyz, l.zxy);
      vec3 i2 = max(g.xyz, l.zxy);
      vec3 x1 = x0 - i1 + C.x;
      vec3 x2 = x0 - i2 + C.y;
      vec3 x3 = x0 - D.y;
      i = mod289(i);
      vec4 p = permute(permute(permute(i.z + vec4(0.0, i1.z, i2.z, 1.0))
        + i.y + vec4(0.0, i1.y, i2.y, 1.0))
        + i.x + vec4(0.0, i1.x, i2.x, 1.0));
      float n_ = 0.142857142857;
      vec3 ns = n_ * D.wyz - D.xzx;
      vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
      vec4 x_ = floor(j * ns.z);
      vec4 y_ = floor(j - 7.0 * x_);
      vec4 x = x_ * ns.x + ns.yyyy;
      vec4 y = y_ * ns.x + ns.yyyy;
      vec4 h = 1.0 - abs(x) - abs(y);
      vec4 b0 = vec4(x.xy, y.xy);
      vec4 b1 = vec4(x.zw, y.zw);
      vec4 s0 = floor(b0) * 2.0 + 1.0;
      vec4 s1 = floor(b1) * 2.0 + 1.0;
      vec4 sh = -step(h, vec4(0.0));
      vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
      vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
      vec3 p0 = vec3(a0.xy, h.x);
      vec3 p1 = vec3(a0.zw, h.y);
      vec3 p2 = vec3(a1.xy, h.z);
      vec3 p3 = vec3(a1.zw, h.w);
      vec4 norm = taylorInvSqrt(vec4(dot(p0,p0), dot(p1,p1), dot(p2,p2), dot(p3,p3)));
      p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
      vec4 m = max(0.6 - vec4(dot(x0,x0), dot(x1,x1), dot(x2,x2), dot(x3,x3)), 0.0);
      m = m * m;
      return 42.0 * dot(m * m, vec4(dot(p0,x0), dot(p1,x1), dot(p2,x2), dot(p3,x3)));
    }

    void main() {
      vec3 samplePos = vec3(gl_FragCoord.xy * uZoom, iTime * uTimeScale);
      float raw = snoise3(samplePos);
      float normalized = (raw + 1.0) * 0.5;
      float scaled = uBands * normalized;
      // Each contour line covers [k - threshold, k] in "scaled" units. Measure the distance to the
      // nearest line centre and fade its edges over about one pixel (anti-aliasing), instead of
      // the hard cut that made the lines look pixelated once the canvas is stretched.
      float halfWidth = uEdgeThreshold * 0.5;
      float k = floor(scaled + halfWidth + 0.5);
      float dist = abs(scaled - (k - halfWidth));
      #ifdef HAS_DERIVATIVES
      float aa = max(fwidth(scaled) * 0.85, 0.0015);
      #else
      float aa = 0.02;
      #endif
      float coverage = 1.0 - smoothstep(halfWidth - aa, halfWidth + aa, dist);
      if (coverage <= 0.0) {
        gl_FragColor = vec4(0.0);
        return;
      }
      float band = floor(mod(k, 4.0));
      vec4 color;
      if (band < 0.5) color = uColor0;
      else if (band < 1.5) color = uColor1;
      else if (band < 2.5) color = uColor2;
      else color = uColor3;
      // Colours are premultiplied, so scaling the whole vector fades the line cleanly.
      gl_FragColor = color * coverage;
    }
  `;

  function compile(type, src) {
    const shader = gl.createShader(type);
    gl.shaderSource(shader, src);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
      console.warn("topo shader compile failed", gl.getShaderInfoLog(shader));
    }
    return shader;
  }
  const program = gl.createProgram();
  gl.attachShader(program, compile(gl.VERTEX_SHADER, vs));
  gl.attachShader(program, compile(gl.FRAGMENT_SHADER, fs));
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    // Keep the themed CSS gradient instead of a blank or garbage canvas.
    console.warn("topo program link failed", gl.getProgramInfoLog(program));
    canvas.style.display = "none";
    throw new Error("topo shader unavailable");
  }
  gl.useProgram(program);
  const buf = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, buf);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  const loc = gl.getAttribLocation(program, "aPos");
  gl.enableVertexAttribArray(loc);
  gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
  const u = (name) => gl.getUniformLocation(program, name);
  gl.uniform1f(u("uBands"), 9.0);
  gl.uniform1f(u("uEdgeThreshold"), 0.16);
  gl.uniform1f(u("uTimeScale"), 0.009);
  // Band colours come from the active theme (--topo-0 … --topo-3 in theme.css), so the field
  // follows light / dark mode instead of being hard-coded.
  const FALLBACK = [
    [1.0, 0.71, 0.62, 0.42],
    [0.66, 0.82, 0.95, 0.36],
    [0.88, 0.69, 0.65, 0.30],
    [0.12, 0.40, 0.56, 0.55],
  ];
  function parseColor(raw, fallback) {
    const value = String(raw || "").trim();
    let m = value.match(/^rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)\s*(?:,\s*([\d.]+)\s*)?\)$/i);
    if (m) {
      return [Number(m[1]) / 255, Number(m[2]) / 255, Number(m[3]) / 255, m[4] === undefined ? 1 : Number(m[4])];
    }
    m = value.match(/^#([0-9a-f]{6})$/i);
    if (m) {
      const n = parseInt(m[1], 16);
      return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255, 1];
    }
    return fallback;
  }
  function applyThemeColors() {
    const style = getComputedStyle(document.documentElement);
    for (let i = 0; i < 4; i++) {
      const c = parseColor(style.getPropertyValue(`--topo-${i}`), FALLBACK[i]);
      // The canvas composites with premultiplied alpha: straight colours would wash out to white
      // on a light page.
      gl.uniform4f(u(`uColor${i}`), c[0] * c[3], c[1] * c[3], c[2] * c[3], c[3]);
    }
  }
  applyThemeColors();

  // The topographic field is soft, so a down-scaled buffer stretched by CSS looks identical
  // while doing a fraction of the per-pixel work. This is what lets phones render it at all and
  // stops a warm laptop from lagging harder the longer the page stays open.
  const coarsePointer = window.matchMedia && window.matchMedia("(pointer: coarse)").matches;
  const isMobile = coarsePointer || /Mobi|Android|iPhone|iPad|iPod/i.test(navigator.userAgent);
  const renderScale = isMobile ? 0.5 : 0.75;
  // Noise is sampled per buffer pixel, so scale the zoom with the buffer: the topographic lines
  // keep the same size on screen whatever the render scale (desktop stays at 0.0028).
  const zoomLoc = u("uZoom");
  const reduceMotion = window.matchMedia &&
    window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const iTimeLoc = u("iTime");
  const uResLoc = u("uRes");

  // A very large window never costs more than this many pixels per frame.
  const MAX_PIXELS = 900000;

  function resize() {
    const area = window.innerWidth * window.innerHeight * renderScale * renderScale;
    const scale = renderScale * Math.min(1, Math.sqrt(MAX_PIXELS / Math.max(1, area)));
    gl.uniform1f(zoomLoc, 0.0021 / scale);
    const w = Math.max(1, Math.round(window.innerWidth * scale));
    const h = Math.max(1, Math.round(window.innerHeight * scale));
    if (canvas.width === w && canvas.height === h) return;
    canvas.width = w;
    canvas.height = h;
    gl.viewport(0, 0, w, h);
    gl.uniform2f(uResLoc, w, h);
  }
  window.addEventListener("resize", resize);
  resize();

  const start = performance.now();
  // The field drifts about 3 px per second, so 12 fps moves each line a quarter pixel per frame:
  // indistinguishable from 60 fps, at a fifth of the GPU work for long sessions.
  const frameBudgetMs = 1000 / 12;
  let rafId = 0;
  let timer = 0;

  function draw(elapsedMs) {
    gl.uniform1f(iTimeLoc, elapsedMs / 1000);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }

  // One timer tick per drawn frame. Asking for every screen refresh and skipping most of them
  // would still wake the browser 60 to 120 times a second for nothing.
  function frame() {
    rafId = 0;
    timer = setTimeout(() => {
      timer = 0;
      if (!shown()) return; // a look without this background: the loop restarts on "nl-themechange"
      rafId = requestAnimationFrame(frame);
    }, frameBudgetMs);
    draw(performance.now() - start);
  }

  /** False when a style hides the canvas (display: none): nothing to paint then. */
  function shown() {
    return canvas.offsetParent !== null || getComputedStyle(canvas).display !== "none";
  }

  function play() {
    if (rafId || timer || reduceMotion || document.hidden || !shown()) return;
    rafId = requestAnimationFrame(frame);
  }

  function stop() {
    if (rafId) cancelAnimationFrame(rafId);
    if (timer) clearTimeout(timer);
    rafId = 0;
    timer = 0;
  }

  // Never keep painting for a tab nobody is looking at.
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) stop();
    else play();
  });

  // A lost GL context (common on mobile under memory pressure) would otherwise freeze the page.
  canvas.addEventListener("webglcontextlost", (event) => {
    event.preventDefault();
    stop();
  }, false);

  window.addEventListener("nl-themechange", () => {
    applyThemeColors();
    if (!shown()) return stop();
    if (reduceMotion) draw(0);
    else play();
  });

  if (reduceMotion) {
    draw(0); // a single static topographic frame, no continuous animation
  } else {
    play();
  }
}
