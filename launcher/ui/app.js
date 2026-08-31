// VOIDFALL LAUNCHER UI — vanilla JS, SSE-driven.
"use strict";

const $ = (id) => document.getElementById(id);
let S = null;          // last /api/state snapshot
let logFilter = "ALL";
const logs = [];
let installedModsLoadedAt = 0;

// A stable star map keeps the void calm between renders while the CSS motion
// gives it the falling-into-darkness feeling from THEME.md.
function seedStarfield() {
  const field = $("starfield");
  if (!field || field.childElementCount) return;
  const seed = [17, 41, 73, 109, 151, 197, 233, 271, 313, 359, 401, 449, 503, 557, 601, 647, 701, 751, 809, 863, 919, 971, 1021, 1069];
  seed.forEach((n, i) => {
    const star = document.createElement("i");
    star.style.left = `${(n * 37) % 100}%`;
    star.style.top = `${(n * 61) % 100}%`;
    star.style.setProperty("--fall-delay", `${-((n * 13) % 9000)}ms`);
    star.style.setProperty("--fall-time", `${6500 + ((n * 17) % 5000)}ms`);
    star.style.setProperty("--star-size", `${i % 9 === 0 ? 3 : i % 4 === 0 ? 2 : 1}px`);
    field.appendChild(star);
  });
}
seedStarfield();

// Keep the atmosphere responsive without moving controls or causing layout
// work. The hero is the only surface that receives pointer parallax.
let pointerFrame = 0;
window.addEventListener("pointermove", (event) => {
  if (pointerFrame) return;
  pointerFrame = requestAnimationFrame(() => {
    pointerFrame = 0;
    const x = ((event.clientX / Math.max(1, window.innerWidth)) - 0.5) * 10;
    const y = ((event.clientY / Math.max(1, window.innerHeight)) - 0.5) * 8;
    document.documentElement.style.setProperty("--pointer-x", `${x.toFixed(2)}px`);
    document.documentElement.style.setProperty("--pointer-y", `${y.toFixed(2)}px`);
  });
}, { passive: true });

/* ---------------- boot ---------------- */
fetchState().then(() => {
  renderAll();
  setInterval(fetchState, 4000);
});
connectSSE();

// OBSIDIAN_HAND Wave 4 (FORK): hide the WELCOME card on the home tab if
// the user previously dismissed it (localStorage). Otherwise leave it
// visible until they click the ✕ button.
(function initWelcome() {
  const card = $("welcome-card");
  const btn = $("welcome-dismiss");
  if (!card || !btn) return;
  if (localStorage.getItem("voidfall:welcomeDismissed") === "1") {
    card.classList.add("hidden");
  }
  btn.addEventListener("click", () => {
    card.classList.add("hidden");
    try { localStorage.setItem("voidfall:welcomeDismissed", "1"); } catch {}
  });
})();
loadLogs();

/* ---------------- state ---------------- */
async function fetchState() {
  try {
    const r = await fetch("/api/state");
    S = await r.json();
    if (!$("ai-model").options.length) initAI();
    renderAll();
  } catch { /* server gone */ }
}

function connectSSE() {
  const es = new EventSource("/api/events");
  es.onmessage = (ev) => {
    let m; try { m = JSON.parse(ev.data); } catch { return; }
    const d = m.data;
    switch (m.kind) {
      case "log":
        pushLog(d.level, d.msg);
        break;
      case "game":
        if (S) S.game = d;
        renderGame();
        renderStatus(d);
        break;
      case "auth":
        if (S) S.authFlow = d;
        renderAuth();
        break;
      case "ai-pull":
        showOut(`pull ${d.model}: ${d.done ? "DONE" : (d.percent ?? "") + "%"}`);
        fetch("/api/ai/status").then(r => r.json()).then(st => { aiStatusCache = st; renderAI(); });
        break;
    }
  };
  es.onerror = () => setTimeout(connectSSE, 2000);
  es.onopen = () => {};
}

async function loadLogs() {
  try {
    const r = await fetch("/api/logs");
    const all = await r.json();
    for (const line of all) {
      const i = line.indexOf("|");
      pushLog(line.slice(0, i), line.slice(i + 1), true);
    }
  } catch {}
}
function pushLog(level, msg, quiet) {
  logs.push({ level, msg });
  if (logs.length > 1500) logs.splice(0, 300);
  renderLogMini();
  renderLogFull(quiet);
}

/* ---------------- rendering ---------------- */
function renderAll() {
  if (!S) return;
  $("foot-version").textContent = S.versionInfo || "—";
  $("root-label").textContent = "";
  renderPlay();
  renderAccounts();
  renderAI();
  renderSettings();
  renderGame();
  renderStatus(S.game);
  renderAuth();
  loadInstalledMods(false);
}

function accountName(uuid) {
  const a = (S?.accounts || []).find(x => x.uuid === uuid);
  return a ? a.name : null;
}

function renderPlay() {
  $("play-meta").textContent = S.versionInfo || `MC ${"1.21.1"} · Fabric`;
  const hash = S.modSha256 ? ` · SHA ${S.modSha256.slice(0, 8)}` : "";
  setChip("chip-modjar", S.modJar ? `MOD: ${S.modJar} · B${S.modBuild || "?"}${hash}` : "MOD: NOT BUILT", !!S.modVerified);
  const accName = accountName(S.selected);
  setChip("chip-account", accName ? `ACCOUNT: ${accName.toUpperCase()}` : "NO ACCOUNT", !!accName);
}

function setChip(id, text, ok) {
  const el = $(id);
  el.textContent = text;
  el.classList.toggle("ok", ok);
  el.classList.toggle("warn", !ok);
}

function stageOrder() {
  return ["manifest", "libraries", "assets", "client", "natives", "jvm"];
}

function renderGame() {
  const g = S?.game || {};
  const stages = [...document.querySelectorAll("#stages li")];
  const idx = stageOrder().indexOf(g.stage);
  stages.forEach((li, i) => {
    li.classList.toggle("done", g.status === "idle" && i < Math.max(idx + 1, 0) && idx >= 0);
    li.classList.toggle("active", (g.status !== "idle") && i === idx);
  });
  if (g.status === "running") stages.forEach(li => li.classList.add("done"));
  const pct = g.total ? Math.min(100, (g.done * 100) / g.total) : 0;
  $("prep-progress").style.width = pct + "%";
  $("status-bar").style.width = pct + "%";
  $("pipeline-count").textContent =
    g.total ? `${g.stage.toUpperCase()} ${fmt(g.done)} / ${fmt(g.total)}` : "";
  $("game-error").textContent = g.error || "";
  $("btn-play").disabled = g.status === "preparing" || g.status === "launching";
  $("btn-play").textContent =
    g.status === "preparing" ? "PREPARING…" :
    g.status === "launching" ? "LAUNCHING…" :
    g.status === "running" ? "IN GAME" : "DESCEND";
  $("btn-stop").classList.toggle("hidden", g.status !== "running");
}

function renderStatus(g) {
  if (!g) return;
  const dot = $("status-dot"), txt = $("status-text"), stg = $("status-stage");
  dot.className = "dot " + (g.status === "running" ? "run" : g.status === "idle" ? "idle" : "busy");
  txt.textContent = g.status.toUpperCase();
  stg.textContent = (g.exit && g.status === "idle") ? `· LAST: ${g.exit}` : g.stage ? `· ${g.stage}` : "";
  const accName = accountName(S?.selected);
  $("status-account").textContent = accName ? `${accName} · voidfall` : "no account";
}

function renderAccounts() {
  const list = $("account-list");
  list.innerHTML = "";
  for (const acc of S.accounts || []) {
    const card = document.createElement("div");
    card.className = "acct-card" + (acc.uuid === S.selected ? " sel" : "");
    const avatar = acc.type === "msa"
      ? `<img src="https://mc-heads.net/avatar/${encodeURIComponent(acc.name)}/36" alt="">`
      : `<div class="acct-avatar">${esc(acc.name[0].toUpperCase())}</div>`;
    card.innerHTML = `
      ${avatar}
      <div style="flex:1">
        <div class="acct-name">${esc(acc.name)}</div>
        <div class="acct-type">${acc.type === "msa" ? "MICROSOFT · ONLINE" : "OFFLINE"} · ${acc.uuid.slice(0, 8)}</div>
      </div>
      <button class="linkish signout">sign out</button>`;
    card.addEventListener("click", async (e) => {
      if (e.target.classList.contains("signout")) {
        await post("/api/account/signout", { uuid: acc.uuid });
      } else {
        await post("/api/account/select", { uuid: acc.uuid });
      }
      fetchState();
    });
    list.appendChild(card);
  }
  if (!(S.accounts || []).length) {
    list.innerHTML = `<div class="dim small">No accounts yet — sign in below.</div>`;
  }
  renderPlay();
}

/* ---------------- auth flow ---------------- */
$("btn-msa").addEventListener("click", () => post("/api/auth/msa/start", {}));
$("auth-cancel").addEventListener("click", () => { post("/api/auth/cancel", {}); hideModal(); });
$("auth-open").addEventListener("click", () => window.open($("auth-url")?.value || $("auth-code").dataset.url, "_blank"));
$("auth-copy").addEventListener("click", async () => {
  try { await navigator.clipboard.writeText($("auth-code").textContent.trim()); toast("code copied"); } catch {}
});

function renderAuth() {
  const f = S?.authFlow || {};
  if (f.active) {
    showModal(f.userCode, f.url);
  } else if (f.account) {
    hideModal(); toast(`signed in as ${f.account.name}`);
    fetchState();
  } else if (f.error) {
    hideModal(); toast(f.error, true);
  }
}
function showModal(code, url) {
  $("auth-modal").classList.remove("hidden");
  if (!code) { $("auth-code").textContent = "·····"; return; }
  $("auth-code").textContent = code.split("").join(" ");
  $("auth-code").dataset.url = url || "https://www.microsoft.com/link";
  // reuse open button without extra element
  $("auth-open").onclick = () => window.open(url || "https://www.microsoft.com/link", "_blank");
}
function hideModal() { $("auth-modal").classList.add("hidden"); }

$("btn-offline").addEventListener("click", async () => {
  const name = $("offline-name").value.trim();
  if (name.length < 2) { toast("name too short", true); return; }
  await post("/api/auth/offline", { name });
  $("offline-name").value = "";
  fetchState();
});

/* ---------------- game actions ---------------- */
$("btn-play").addEventListener("click", () => {
  post("/api/game/launch", {
    serverAddr: $("server-input").value.trim(),
    fullscreen: $("opt-fullscreen").checked,
  }).catch(() => toast("launch failed to start", true));
});
$("btn-stop").addEventListener("click", () => post("/api/game/stop", {}));
$("goto-logs").addEventListener("click", () => switchView("logs"));

/* ---------------- mod library ---------------- */
async function loadInstalledMods(force = false) {
  const box = $("installed-mods"); if (!box) return;
  if (!force && Date.now() - installedModsLoadedAt < 8000) return;
  try {
    const r = await fetch("/api/mods/installed"), data = await r.json();
    installedModsLoadedAt = Date.now();
    box.innerHTML = (data.mods || []).map(m => '<div class="installed-mod"><div><div class="acct-name">' + esc(m.filename) + '</div><div class="small dim mono">' + fmtBytes(m.size) + '</div></div><button class="linkish remove-mod" data-file="' + esc(m.filename) + '">REMOVE</button></div>').join("") || '<div class="empty-state">No optional mods installed yet.</div>';
    box.querySelectorAll(".remove-mod").forEach(btn => btn.addEventListener("click", async () => {
      try { await post("/api/mods/remove", { filename: btn.dataset.file }); toast("mod removed"); loadInstalledMods(true); }
      catch (e) { toast(e.message, true); }
    }));
  } catch { box.innerHTML = '<div class="empty-state">Could not read the instance mods folder.</div>'; }
}
async function searchMods() {
  const q = $("mod-search").value.trim(); if (!q) { toast("enter a mod name first", true); return; }
  const source = $("mod-source").value;
  $("mod-library-status").textContent = "SEARCHING…"; $("mod-results").innerHTML = '<div class="empty-state">Querying Modrinth…</div>';
  try {
    const r = await fetch("/api/mods/search?source=" + encodeURIComponent(source) + "&q=" + encodeURIComponent(q)), data = await r.json();
    if (!r.ok) throw new Error(data.error || "search failed");
    const box = $("mod-results");
    box.innerHTML = (data.hits || []).map(m => '<article class="mod-card"><div class="mod-icon">' + (m.icon_url ? '<img src="' + esc(m.icon_url) + '" alt="">' : 'V') + '</div><div class="mod-copy"><div class="mod-title">' + esc(m.title) + '</div><div class="small dim">' + esc(m.description || "No description") + '</div><div class="small mono dim">' + fmt(m.downloads) + ' downloads · ' + esc(source) + '</div></div><button class="btn mod-install" data-source="' + esc(source) + '" data-id="' + esc(m.project_id) + '">INSTALL</button></article>').join("") || '<div class="empty-state">No Fabric 1.21.1 mods found.</div>';
    box.querySelectorAll(".mod-install").forEach(btn => btn.addEventListener("click", async () => {
      btn.disabled = true; btn.textContent = "INSTALLING…";
      try { await post("/api/mods/install", { projectId: btn.dataset.id, source: btn.dataset.source }); btn.textContent = "INSTALLED"; toast("mod installed"); loadInstalledMods(true); }
      catch (e) { btn.disabled = false; btn.textContent = "INSTALL"; toast(e.message, true); }
    }));
    $("mod-library-status").textContent = (data.hits || []).length + " RESULTS";
  } catch (e) { $("mod-results").innerHTML = '<div class="empty-state">' + esc(e.message) + '</div>'; $("mod-library-status").textContent = "OFFLINE"; }
}
$("mod-search-btn").addEventListener("click", searchMods);
$("mod-search").addEventListener("keydown", e => { if (e.key === "Enter") searchMods(); });
$("mod-refresh").addEventListener("click", () => loadInstalledMods(true));
function fmtBytes(n) { return n > 1048576 ? (n / 1048576).toFixed(1) + " MB" : Math.round(n / 1024) + " KB"; }

/* ---------------- AI ---------------- */
let aiStatusCache = null;
const DEFAULT_MODELS = ["qwen2.5:1.5b", "llama3.2:3b", "mistral:7b"];

async function initAI() {
  aiStatusCache = await (await fetch("/api/ai/status")).json();
  renderAI();
}
function renderAI() {
  const st = aiStatusCache || (S ? { ollamaRunning: false, models: [], llm: S.llm } : null);
  if (!st) return;
  const pill = $("ai-pill");
  pill.textContent = st.ollamaRunning ? "OLLAMA DETECTED" : "OLLAMA OFFLINE";
  pill.className = "pill " + (st.ollamaRunning ? "ok" : "bad");
  $("ai-help").classList.toggle("hidden", st.ollamaRunning);
  const models = st.models.length ? st.models : DEFAULT_MODELS;
  const sel = $("ai-model");
  const cur = st.llm.model || DEFAULT_MODELS[0];
  sel.innerHTML = models.map(m =>
    `<option value="${esc(m)}" ${m === cur ? "selected" : ""}>${esc(m)}</option>`).join("");
  if (!models.includes(cur)) sel.insertAdjacentHTML("afterbegin", `<option selected value="${esc(cur)}">${esc(cur)}</option>`);
  $("ai-enabled").checked = !!st.llm.enabled;
  $("ai-no-gpu").checked = !!st.llm.noGpu;
  // Batch 4: Ollama update-available pill
  const updatePill = $("ai-update-pill");
  const updateBtn = $("ai-update-btn");
  if (updatePill && updateBtn) {
    if (st.ollamaUpdateAvailable) {
      updatePill.textContent = "UPDATE AVAILABLE · " + (st.ollamaLatestVersion || "newer");
      updatePill.className = "pill warn";
      updatePill.classList.remove("hidden");
      updateBtn.classList.remove("hidden");
    } else {
      updatePill.classList.add("hidden");
      updateBtn.classList.add("hidden");
    }
  }
  // Populate GPU section from llm config (canonical home).
  if ($("ai-gpu-mode")) {
    const mode = (st.llm.gpuMode || (st.llm.noGpu ? "cpu" : "auto"));
    $("ai-gpu-mode").value = mode;
    const layers = (st.llm.gpuLayers != null ? st.llm.gpuLayers : -1);
    $("ai-gpu-layers").value = layers;
    $("ai-gpu-layers-label").textContent = layers < 0 ? "all" : String(layers);
  }
  // Detect GPU (best-effort; non-blocking)
  detectAndRenderGPU();
}

async function detectAndRenderGPU() {
  const el = $("ai-gpu-detected");
  if (!el) return;
  el.textContent = "Detecting GPU…";
  try {
    const r = await fetch("/api/ai/gpu/detect");
    if (!r.ok) throw new Error("HTTP " + r.status);
    const d = await r.json();
    if (!d.vendor || d.vendor === "unknown") {
      el.textContent = "No discrete GPU detected. Ollama will use CPU.";
      el.classList.add("dim");
    } else {
      el.textContent = `Detected: ${d.vendor.toUpperCase()} — ${d.model || "(unknown model)"}`;
      el.classList.remove("dim");
    }
  } catch (e) {
    el.textContent = "GPU detection unavailable: " + e.message;
    el.classList.add("dim");
  }
}

if ($("ai-gpu-layers")) {
  $("ai-gpu-layers").addEventListener("input", () => {
    const v = parseInt($("ai-gpu-layers").value, 10);
    $("ai-gpu-layers-label").textContent = v < 0 ? "all" : String(v);
  });
}
if ($("ai-gpu-detect-refresh")) {
  $("ai-gpu-detect-refresh").addEventListener("click", detectAndRenderGPU);
}
if ($("ai-gpu-apply")) {
  $("ai-gpu-apply").addEventListener("click", async () => {
    const status = $("ai-gpu-status");
    const mode = $("ai-gpu-mode").value;
    const layers = parseInt($("ai-gpu-layers").value, 10);
    status.textContent = "applying…";
    try {
      const r = await post("/api/ai/gpu", { mode, layers });
      status.textContent = "applied (Ollama restarted)";
      toast("GPU backend set to " + mode);
    } catch (e) {
      status.textContent = "failed: " + e.message;
      toast("GPU apply failed: " + e.message, true);
    }
  });
}

if ($("ai-update-btn")) {
  $("ai-update-btn").addEventListener("click", async () => {
    const btn = $("ai-update-btn");
    btn.disabled = true;
    btn.textContent = "UPDATING…";
    try {
      await post("/api/ai/update-ollama", {});
      toast("update started — progress in live output");
      // Poll status to update pill
      setTimeout(async () => {
        try {
          aiStatusCache = await (await fetch("/api/ai/status")).json();
          renderAI();
        } catch (e) {}
      }, 8000);
    } catch (e) {
      toast("update failed: " + e.message, true);
      btn.disabled = false;
      btn.textContent = "UPDATE OLLAMA";
    }
  });
}
$("ai-save").addEventListener("click", async () => {
  // Keep the GPU dropdown in sync with the legacy "no GPU" checkbox.
  if ($("ai-gpu-mode") && $("ai-no-gpu")) {
    $("ai-gpu-mode").value = $("ai-no-gpu").checked ? "cpu" : "auto";
  }
  await post("/api/ai/config", { enabled: $("ai-enabled").checked, model: $("ai-model").value, noGpu: $("ai-no-gpu").checked });
  toast("llm.json written — mod reads it on next launch");
});
$("ai-test").addEventListener("click", async () => {
  showOut("testing " + ($("ai-model").value || "") + " …");
  const r = await post("/api/ai/test", { model: $("ai-model").value });
  showOut(r.ok
    ? `OK in ${r.ms} ms → "${r.reply}"`
    : `FAILED (${r.ms} ms): ${r.error}\n` + (r.error || "").includes("connection refused")
      ? "Is Ollama running? Try:  ollama serve" : "");
});
$("ai-pull").addEventListener("click", () => {
  const model = $("ai-pull-model").value.trim();
  if (!model) { toast("type a model name first", true); return; }
  showOut(`pulling ${model} …`);
  post("/api/ai/pull", { model });
});

/* ---------------- AI: curated quick-install ---------------- */

let recommendedCache = null;

async function loadRecommendedModels() {
  const list = $("ai-models-list");
  if (!list) return;
  list.innerHTML = `<div class="empty-state small dim">Fetching...</div>`;
  try {
    const r = await fetch("/api/ai/models/recommended");
    if (!r.ok) throw new Error("HTTP " + r.status);
    const data = await r.json();
    recommendedCache = data.models || [];
    renderRecommendedModels();
  } catch (e) {
    list.innerHTML = `<div class="empty-state small bad">Failed to load: ${esc(String(e))}</div>`;
  }
}

function renderRecommendedModels() {
  const list = $("ai-models-list");
  if (!list) return;
  const models = recommendedCache || [];
  if (!models.length) {
    list.innerHTML = `<div class="empty-state small dim">No recommended models.</div>`;
    return;
  }
  list.innerHTML = models.map(m => {
    const badges = [];
    if (m.installed) badges.push(`<span class="badge-installed">INSTALLED</span>`);
    if (m.default && !m.installed) badges.push(`<span class="badge-default">DEFAULT</span>`);
    badges.push(`<span class="badge-size">${m.sizeGB} GB</span>`);
    const activeClass = m.active ? " active" : "";
    const installedClass = m.installed ? " installed" : "";
    const btn = m.installed
      ? (m.active ? `<button class="btn chamfer ai-model-btn" disabled>ACTIVE</button>` : `<button class="btn chamfer ai-model-btn" disabled>READY</button>`)
      : `<button class="btn-primary chamfer ai-model-btn" data-tag="${esc(m.tag)}">INSTALL</button>`;
    return `
      <div class="ai-model-row${activeClass}${installedClass}" data-tag="${esc(m.tag)}">
        <div class="ai-model-meta">
          <div class="ai-model-name">${esc(m.label)}</div>
          <div class="ai-model-tag">${esc(m.tag)}</div>
          <div class="ai-model-desc">${esc(m.description)}</div>
        </div>
        <div class="ai-model-badges">
          ${badges.join(" ")}
          ${btn}
        </div>
      </div>`;
  }).join("");
  // Wire install buttons
  list.querySelectorAll(".ai-model-btn[data-tag]").forEach(btn => {
    btn.addEventListener("click", async () => {
      const tag = btn.dataset.tag;
      btn.disabled = true;
      btn.textContent = "INSTALLING…";
      showOut(`installing ${tag} …`);
      try {
        await post("/api/ai/install", { model: tag });
        // Listen for completion via SSE
        toast("install started — progress in live output");
      } catch (e) {
        toast("install failed: " + e.message, true);
        btn.disabled = false;
        btn.textContent = "INSTALL";
      }
    });
  });
}

$("ai-models-refresh").addEventListener("click", loadRecommendedModels);

// Auto-load when the AI view becomes visible
document.querySelectorAll(".nav-item").forEach(btn => {
  btn.addEventListener("click", () => {
    if (btn.dataset.view === "ai") setTimeout(loadRecommendedModels, 100);
  });
});

/* ---------------- settings ---------------- */
function renderSettings() {
  const s = S.settings || {};
  $("set-ram").value = s.ramMB || 4096;
  $("ram-label").textContent = ((s.ramMB || 4096) / 1024).toFixed(1).replace(/\.0$/, "") + " GB";
  $("set-java").value = s.javaPath || "";
  $("set-jvmargs").value = s.extraJvmArgs || "";
  $("set-clientid").value = s.customMsClientId || "";
  if (document.activeElement !== $("set-curseforge")) $("set-curseforge").value = "";
}
$("set-ram").addEventListener("input", () => {
  $("ram-label").textContent = ($("set-ram").value / 1024).toFixed(1).replace(/\.0$/, "") + " GB";
});
$("set-save").addEventListener("click", async () => {
  const body = {
    ramMB: parseInt($("set-ram").value, 10),
    javaPath: $("set-java").value.trim(),
    extraJvmArgs: $("set-jvmargs").value.trim(),
    customMsClientId: $("set-clientid").value.trim(),
    curseForgeApiKey: $("set-curseforge").value.trim(),
  };
  const r = await post("/api/settings", body);
  $("java-status").textContent = "java: " + (r.java || "?");
  toast("settings saved"); fetchState();
});

/* ---------------- logs view ---------------- */
document.querySelectorAll("#log-filters .filter").forEach(btn => {
  btn.addEventListener("click", () => {
    document.querySelectorAll("#log-filters .filter").forEach(b => b.classList.remove("active"));
    btn.classList.add("active");
    logFilter = btn.dataset.f;
    renderLogFull(true);
  });
});
$("log-clear").addEventListener("click", () => { logs.length = 0; renderLogFull(true); });

// Batch 3: COPY = copy currently-visible filtered lines to clipboard
$("log-copy").addEventListener("click", async () => {
  const visible = logFilter === "ALL" ? logs : logs.filter(l => l.level === logFilter);
  const text = visible.map(l => l.level + " " + l.msg).join("\n");
  await copyText(text);
  toast(`copied ${visible.length} log lines`);
});

// Batch 3: COPY ERRORS = fetch the last 20 ERROR lines from the server (covers
// errors that scrolled off the client's local ring buffer).
$("log-copy-errors").addEventListener("click", async () => {
  try {
    const r = await fetch("/api/logs/recent?level=ERROR&limit=20");
    if (!r.ok) throw new Error("HTTP " + r.status);
    const data = await r.json();
    const text = (Array.isArray(data) ? data : []).join("\n");
    await copyText(text);
    toast(`copied ${data.length || 0} recent error lines`);
  } catch (e) {
    toast("copy errors failed: " + e.message, true);
  }
});

async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
  } catch (e) {
    // Fallback: textarea + execCommand
    const ta = document.createElement("textarea");
    ta.value = text;
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    document.body.removeChild(ta);
  }
}

function renderLogMini() {
  const tail = logs.slice(-14);
  $("log-mini").innerHTML = tail.map(fmtLine).join("\n");
  $("log-mini").scrollTop = $("log-mini").scrollHeight;
}
function renderLogFull(force) {
  const el = $("log-full");
  const visible = logFilter === "ALL" ? logs : logs.filter(l => l.level === logFilter);
  // Batch 3: each ERROR/WARN line gets a per-line COPY button
  el.innerHTML = visible.map((l, idx) => {
    const base = fmtLine(l);
    const copyBtn = (l.level === "ERROR" || l.level === "WARN" || l.level === "FAIL")
      ? `<button class="log-line-copy" data-idx="${idx}">COPY</button>`
      : "";
    return `<div class="log-line l-${l.level}" data-idx="${idx}">${base}${copyBtn}</div>`;
  }).join("");
  // Wire per-line copy buttons
  el.querySelectorAll(".log-line-copy").forEach(btn => {
    btn.addEventListener("click", async (ev) => {
      ev.stopPropagation();
      const idx = parseInt(btn.dataset.idx, 10);
      const l = visible[idx];
      if (!l) return;
      await copyText(l.level + " " + l.msg);
      toast("copied 1 line");
    });
  });
  if ($("autoscroll").checked || force) el.scrollTop = el.scrollHeight;
}
function fmtLine(l) { return `<span class="l-${l.level}">${esc(l.msg)}</span>`; }

/* ---------------- nav ---------------- */
document.querySelectorAll(".nav-item").forEach(btn => {
  btn.addEventListener("click", () => switchView(btn.dataset.view));
});
function switchView(name) {
  document.querySelectorAll(".nav-item").forEach(b => b.classList.toggle("active", b.dataset.view === name));
  document.querySelectorAll(".view").forEach(v => v.classList.toggle("active", v.dataset.view === name));
  if (name === "logs") renderLogFull(true);
  if (name === "ai" && !aiStatusCache) initAI();
  if (name === "mods") loadInstalledMods();
}

/* ---------------- helpers ---------------- */
async function post(url, body) {
  const r = await fetch(url, {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body || {}),
  });
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(data.error || r.status);
  return data;
}
function esc(s) {
  return String(s ?? "").replace(/[&<>"']/g, c =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}
function fmt(n) { return n >= 1e6 ? (n / 1e6).toFixed(1) + "M" : n >= 1e3 ? (n / 1e3).toFixed(0) + "k" : String(n); }
function toast(msg, isErr) {
  const t = document.createElement("div");
  t.className = "toast" + (isErr ? " err" : "");
  t.textContent = msg;
  $("toasts").appendChild(t);
  setTimeout(() => t.remove(), 3800);
}
function showOut(text) {
  const el = $("ai-out");
  el.textContent += (el.textContent ? "\n" : "") + text;
  el.classList.remove("hidden");
  el.scrollTop = el.scrollHeight;
}
