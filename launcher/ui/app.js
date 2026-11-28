// VOIDFALL launcher UI — vanilla JS, SSE-driven. "The Void" design system.
"use strict";

const $ = (id) => document.getElementById(id);
let S = null;          // last /api/state snapshot
let logFilter = "ALL";
const logs = [];
let installedModsLoadedAt = 0;
let wizardMode = false;

/* ---------------- boot ---------------- */
fetchState().then(() => {
  maybeStartWizard();
  renderAll();
  setInterval(fetchState, 4000);
});
connectSSE();
loadLogs();

/* first run: no account AND nothing prepared -> walk the user in */
function maybeStartWizard() {
  if (localStorage.getItem("voidfall:wizardDone") === "1") return;
  const s = S;
  if (!s) return;
  const hasAccount = (s.accounts || []).length > 0;
  const ready = s.game && s.game.stage === "ready";
  if (!hasAccount && !ready) {
    wizardMode = true;
    switchView("wizard");
    runWizardChecks();
  } else {
    localStorage.setItem("voidfall:wizardDone", "1");
  }
}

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
        showOut(`pull ${d.model}: ${d.done ? "done" : (d.percent ?? "") + "%"}`);
        refreshAIServer();
        loadRecommendedModels();
        break;
    }
  };
  es.onerror = () => setTimeout(connectSSE, 2000);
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
  $("foot-version").textContent = S.versionInfo || "";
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

/* Play status board: chips turn plain-words; every missing piece gets a fix-chip */
function renderPlay() {
  $("play-meta").textContent = S.versionInfo || "MC 1.21.1 / Fabric";
  const hash = S.modSha256 ? ` · ${S.modSha256.slice(0, 8)}` : "";
  setChip("chip-modjar", S.modJar ? `${S.modJar} · b${S.modBuild || "?"}${hash}` : "Mod not built", !!S.modVerified);
  const accName = accountName(S.selected);
  setChip("chip-account", accName ? accName : "No account", !!accName);

  const fixes = [];
  if (!S.modVerified) {
    fixes.push({ msg: "The mod jar isn't built yet.", btn: "Build the mod", act: buildMod });
  }
  if (!accName) {
    fixes.push({ msg: "No account selected.", btn: "Add account", act: () => switchView("account") });
  }
  fetch("/api/java").then(r => r.json()).then(j => {
    if (j.fallback === "true") {
      setChip("chip-java", "Java: PATH fallback", false);
      fixes.push({ msg: "The configured java.exe is missing — a different copy from PATH would be used.", btn: "Fix in Settings", act: () => switchView("settings") });
    } else if (j.ok === "false") {
      setChip("chip-java", "Java not found", false);
      fixes.push({ msg: "No usable java.exe found.", btn: "Find Java", act: () => switchView("settings") });
    } else {
      setChip("chip-java", "Java OK", true);
    }
    renderFixChips(fixes);
  }).catch(() => {
    setChip("chip-java", "Java…", false);
    renderFixChips(fixes);
  });
}

function renderFixChips(fixes) {
  const box = $("fix-chips");
  if (!box) return;
  box.innerHTML = "";
  for (const f of fixes) {
    const el = document.createElement("div");
    el.className = "fix-chip";
    el.innerHTML = `<span class="msg">${esc(f.msg)}</span>`;
    const btn = document.createElement("button");
    btn.textContent = f.btn;
    btn.addEventListener("click", f.act);
    el.appendChild(btn);
    box.appendChild(el);
  }
}

async function buildMod() {
  toast("Build runs a few minutes — progress in Logs");
  switchView("logs");
  try {
    const r = await fetch("/api/mod/build", { method: "POST" });
    if (!r.ok) {
      let why = "HTTP " + r.status;
      try { const j = await r.json(); if (j && j.error) why = j.error; } catch (_) {}
      throw new Error(why);
    }
  } catch (e) { toast("Couldn't start build: " + e.message, true); }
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
    g.total ? `${g.stage} ${fmt(g.done)} / ${fmt(g.total)}` : "";
  $("game-error").textContent = g.error || "";
  const play = $("btn-play");
  const busy = g.status === "preparing" || g.status === "launching";
  play.disabled = busy;
  play.classList.toggle("is-loading", busy);
  play.textContent = busy ? "Working" : g.status === "running" ? "In game" : "Play";
  $("btn-stop").classList.toggle("hidden", g.status !== "running");
  // wizard progress mirrors the same state
  $("wiz-progress").style.width = pct + "%";
  $("wiz-progress-label").textContent = g.total ? `${g.stage} ${g.done}/${g.total}` : "";
  if (g.status === "idle" && g.stage === "ready" && wizardMode) {
    $("wiz-progress").style.width = "100%";
    $("wiz-progress-label").textContent = "download complete";
  }
}

function renderStatus(g) {
  if (!g) return;
  const dot = $("status-dot"), txt = $("status-text"), stg = $("status-stage");
  dot.className = "dot " + (g.status === "running" ? "run" : g.status === "idle" ? "idle" : "busy");
  txt.textContent = g.status === "running" ? "In game" : g.status[0].toUpperCase() + g.status.slice(1);
  stg.textContent = (g.exit && g.status === "idle") ? `last: ${g.exit}` : g.stage ? g.stage : "";
  const accName = accountName(S?.selected);
  $("status-account").textContent = accName ? `${accName}` : "";
}

function renderAccounts() {
  const list = $("account-list");
  list.innerHTML = "";
  for (const acc of S.accounts || []) {
    const card = document.createElement("div");
    card.className = "acct-card" + (acc.uuid === S.selected ? " sel" : "");
    card.tabIndex = 0;
    const avatar = acc.type === "msa"
      ? `<img src="https://mc-heads.net/avatar/${encodeURIComponent(acc.name)}/36" alt="">`
      : `<div class="acct-avatar">${esc(acc.name[0].toUpperCase())}</div>`;
    card.innerHTML = `
      ${avatar}
      <div style="flex:1">
        <div class="acct-name">${esc(acc.name)}</div>
        <div class="acct-type">${acc.type === "msa" ? "Microsoft · online" : "offline"} · ${acc.uuid.slice(0, 8)}</div>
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
    list.innerHTML = `<div class="empty-state">No accounts yet. Sign in below.</div>`;
  }
  renderPlay();
}

/* ---------------- auth flow ---------------- */
$("btn-msa").addEventListener("click", () => post("/api/auth/msa/start", {}));
$("wiz-msa").addEventListener("click", () => { post("/api/auth/msa/start", {}); });
$("auth-cancel").addEventListener("click", () => { post("/api/auth/cancel", {}); hideModal(); });
$("auth-open").addEventListener("click", () => window.open($("auth-code").dataset.url || "https://www.microsoft.com/link", "_blank"));
$("auth-copy").addEventListener("click", async () => {
  try { await navigator.clipboard.writeText($("auth-code").textContent.replace(/\s/g, "")); toast("Code copied"); } catch {}
});

function renderAuth() {
  const f = S?.authFlow || {};
  if (f.active) {
    showModal(f.userCode, f.url);
  } else if (f.account) {
    hideModal(); toast(`Signed in as ${f.account.name}`);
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
}
function hideModal() { $("auth-modal").classList.add("hidden"); }

$("btn-offline").addEventListener("click", async () => {
  const name = $("offline-name").value.trim();
  if (name.length < 2) { toast("Name too short", true); return; }
  await post("/api/auth/offline", { name });
  $("offline-name").value = "";
  fetchState();
});

/* ---------------- game actions ---------------- */
$("btn-play").addEventListener("click", () => {
  post("/api/game/launch", {
    serverAddr: $("server-input").value.trim(),
    fullscreen: $("opt-fullscreen").checked,
  }).catch(() => toast("Couldn't start launch", true));
});
$("btn-stop").addEventListener("click", () => post("/api/game/stop", {}));
$("goto-logs").addEventListener("click", () => switchView("logs"));

/* ---------------- wizard ---------------- */
async function runWizardChecks() {
  const box = $("wiz-checks");
  box.innerHTML = `<div class="check-row"><span>Checking…</span></div>`;
  const checks = [];
  try {
    const j = await (await fetch("/api/java")).json();
    checks.push({ label: "Java runtime", ok: j.ok === "true", bad: j.ok === "true" ? "" : "not found — pick it in Settings" });
  } catch { checks.push({ label: "Java runtime", ok: false, bad: "check failed" }); }
  checks.push({ label: "Voidfall mod jar", ok: !!S?.modVerified, bad: "not built — the Play screen gets a Build button" });
  box.innerHTML = checks.map(c =>
    `<div class="check-row ${c.ok ? "ok" : "bad"}">
      <span>${esc(c.label)}</span>
      <span class="state">${c.ok ? "OK" : esc(c.bad)}</span>
    </div>`).join("");
}
$("wiz-recheck").addEventListener("click", () => { fetchState().then(runWizardChecks); });
$("wiz-next1").addEventListener("click", () => wizardStep(2));
$("wiz-download").addEventListener("click", async () => {
  const btn = $("wiz-download");
  btn.disabled = true; btn.classList.add("is-loading");
  try {
    await post("/api/game/prepare", {});
    toast("Download started");
    const poll = setInterval(() => {
      if (!wizardMode) { clearInterval(poll); return; }
      const g = S?.game || {};
      if (g.status === "idle" && (g.stage === "ready" || g.error)) {
        clearInterval(poll);
        btn.disabled = false; btn.classList.remove("is-loading");
        btn.textContent = g.error ? "Retry" : "Downloaded";
        if (!g.error) wizardStep(3);
      }
    }, 1000);
  } catch (e) {
    btn.disabled = false; btn.classList.remove("is-loading");
    toast("Download failed to start: " + e.message, true);
  }
});
$("wiz-skip").addEventListener("click", () => wizardStep(3));
$("wiz-offline").addEventListener("click", async () => {
  const name = $("wiz-offline-name").value.trim();
  if (name.length < 2) { toast("Name too short", true); return; }
  await post("/api/auth/offline", { name });
  fetchState();
  toast("Offline account added");
});
$("wiz-done").addEventListener("click", () => {
  wizardMode = false;
  localStorage.setItem("voidfall:wizardDone", "1");
  switchView("play");
});
function wizardStep(n) {
  document.querySelectorAll(".wizard-step").forEach(s =>
    s.classList.toggle("hidden", s.dataset.step !== String(n)));
  if (n === 1) runWizardChecks();
}

/* ---------------- mod library ---------------- */
async function loadInstalledMods(force = false) {
  const box = $("installed-mods"); if (!box) return;
  if (!force && Date.now() - installedModsLoadedAt < 8000) return;
  try {
    const r = await fetch("/api/mods/installed"), data = await r.json();
    installedModsLoadedAt = Date.now();
    const core = (data.mods || []).filter(m => !m.filename.startsWith("void-client-") && !m.filename.startsWith("fabric-api-"));
    box.innerHTML = core.map(m => '<div class="installed-mod"><div><div class="acct-name">' + esc(m.filename) + '</div><div class="small dim mono">' + fmtBytes(m.size) + '</div></div><button class="linkish remove-mod" data-file="' + esc(m.filename) + '">Remove</button></div>').join("") || '<div class="empty-state">Nothing extra installed — the core Voidfall mod ships with the launcher.</div>';
    box.querySelectorAll(".remove-mod").forEach(btn => btn.addEventListener("click", async () => {
      try { await post("/api/mods/remove", { filename: btn.dataset.file }); toast("Mod removed"); loadInstalledMods(true); }
      catch (e) { toast(e.message, true); }
    }));
  } catch { box.innerHTML = '<div class="empty-state">Could not read the mods folder.</div>'; }
}
async function searchMods() {
  const q = $("mod-search").value.trim(); if (!q) { toast("Type a mod name first", true); return; }
  const source = $("mod-source").value;
  $("mod-library-status").textContent = "Searching";
  $("mod-results").innerHTML = '<div class="empty-state">Searching ' + esc(source) + '…</div>';
  try {
    const r = await fetch("/api/mods/search?source=" + encodeURIComponent(source) + "&q=" + encodeURIComponent(q)), data = await r.json();
    if (!r.ok) throw new Error(data.error || "search failed");
    const box = $("mod-results");
    box.innerHTML = (data.hits || []).map(m => '<article class="mod-card"><div class="mod-icon">' + (m.icon_url ? '<img src="' + esc(m.icon_url) + '" alt="">' : 'V') + '</div><div class="mod-copy"><div class="mod-title">' + esc(m.title) + '</div><div class="small dim">' + esc(m.description || "No description") + '</div><div class="small mono muted">' + fmt(m.downloads) + ' downloads · ' + esc(source) + '</div></div><button class="btn mod-install" data-source="' + esc(source) + '" data-id="' + esc(m.project_id) + '">Install</button></article>').join("") || '<div class="empty-state">No Fabric 1.21.1 mods matched.</div>';
    box.querySelectorAll(".mod-install").forEach(btn => btn.addEventListener("click", async () => {
      btn.disabled = true; btn.classList.add("is-loading");
      try { await post("/api/mods/install", { projectId: btn.dataset.id, source: btn.dataset.source }); btn.textContent = "Installed"; toast("Mod installed"); loadInstalledMods(true); }
      catch (e) { btn.disabled = false; btn.classList.remove("is-loading"); toast(e.message, true); }
    }));
    $("mod-library-status").textContent = (data.hits || []).length + " results";
  } catch (e) { $("mod-results").innerHTML = '<div class="empty-state">' + esc(e.message) + '</div>'; $("mod-library-status").textContent = "Offline"; }
}
$("mod-search-btn").addEventListener("click", searchMods);
$("mod-search").addEventListener("keydown", e => { if (e.key === "Enter") searchMods(); });
$("mod-refresh").addEventListener("click", () => loadInstalledMods(true));
function fmtBytes(n) { return n > 1048576 ? (n / 1048576).toFixed(1) + " MB" : Math.round(n / 1024) + " KB"; }

/* ---------------- AI: server status row ---------------- */
let aiServerCache = null;

async function refreshAIServer() {
  try {
    aiServerCache = await (await fetch("/api/ai/server")).json();
    renderAIServer();
  } catch {}
}

function renderAIServer() {
  const st = aiServerCache;
  if (!st) return;
  const word = $("ai-word"), dot = $("ai-dot");
  word.textContent = { "RUNNING": "Running", "IDLE": "Idle", "OFFLINE": "Offline" }[st.word] || st.word;
  dot.className = "dot " + (st.word === "RUNNING" ? "run" : st.word === "IDLE" ? "busy" : "idle");
  $("ai-endpoint").textContent = st.endpoint ? `${st.endpoint} · ${st.models ? st.models.length : 0} models` : "";
  $("ai-memory").textContent = st.version ? `ollama ${st.version}` : "";
  $("ai-autostart").checked = !!st.autostart;
  $("ai-setup-hero").classList.toggle("hidden", !!st.cliPath);
}

$("ai-start").addEventListener("click", () => { post("/api/ai/server", { action: "start" }).then(() => setTimeout(refreshAIServer, 1500)); toast("Starting Ollama"); });
$("ai-stop").addEventListener("click", async () => {
  try { await post("/api/ai/server", { action: "stop" }); refreshAIServer(); }
  catch (e) { toast(e.message, true); }
});
$("ai-restart").addEventListener("click", () => { post("/api/ai/server", { action: "restart" }).then(() => setTimeout(refreshAIServer, 2500)); toast("Restarting Ollama"); });
$("ai-autostart").addEventListener("change", () => post("/api/ai/autostart", { enabled: $("ai-autostart").checked }));
$("ai-diagnostics-btn").addEventListener("click", async () => {
  const d = $("ai-diagnostics");
  d.classList.toggle("hidden");
  if (!d.classList.contains("hidden")) await renderCapability(true);
});
setInterval(refreshAIServer, 10000);
refreshAIServer();

/* one-button runtime install */
$("ai-install-ollama").addEventListener("click", async () => {
  const btn = $("ai-install-ollama");
  btn.disabled = true; btn.classList.add("is-loading");
  try {
    await post("/api/ai/install", { model: "qwen2.5:1.5b" });
    toast("Installing Ollama + default model — progress in Logs");
    btn.textContent = "Installing…";
  } catch (e) {
    toast("Install failed: " + e.message, true);
    btn.disabled = false; btn.classList.remove("is-loading");
  }
});

/* ---------------- AI: config surface ---------------- */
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
  pill.textContent = st.ollamaRunning ? "Detected" : "Offline";
  pill.className = "pill " + (st.ollamaRunning ? "ok" : "bad");
  const models = st.models.length ? st.models : DEFAULT_MODELS;
  const sel = $("ai-model");
  const cur = st.llm.model || DEFAULT_MODELS[0];
  sel.innerHTML = models.map(m =>
    `<option value="${esc(m)}" ${m === cur ? "selected" : ""}>${esc(m)}</option>`).join("");
  if (!models.includes(cur)) sel.insertAdjacentHTML("afterbegin", `<option selected value="${esc(cur)}">${esc(cur)}</option>`);
  $("ai-enabled").checked = !!st.llm.enabled;
  if ($("ai-gpu-mode")) {
    const mode = (st.llm.gpuMode || (st.llm.noGpu ? "cpu" : "auto"));
    $("ai-gpu-mode").value = mode;
    const layers = (st.llm.gpuLayers != null ? st.llm.gpuLayers : -1);
    $("ai-gpu-layers").value = layers;
    $("ai-gpu-layers-label").textContent = layers < 0 ? "all" : String(layers);
  }
  detectAndRenderGPU();
  renderCapability();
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
      el.textContent = "No discrete GPU detected — Ollama will use CPU.";
      el.classList.add("dim");
    } else {
      el.textContent = `Detected: ${d.vendor.toUpperCase()} · ${d.model || "unknown model"}`;
      el.classList.remove("dim");
    }
  } catch (e) {
    el.textContent = "GPU detection unavailable: " + e.message;
    el.classList.add("dim");
  }
}

$("ai-gpu-layers").addEventListener("input", () => {
  const v = parseInt($("ai-gpu-layers").value, 10);
  $("ai-gpu-layers-label").textContent = v < 0 ? "all" : String(v);
});
$("ai-gpu-detect-refresh").addEventListener("click", detectAndRenderGPU);
$("ai-gpu-apply").addEventListener("click", async () => {
  const status = $("ai-gpu-status");
  const mode = $("ai-gpu-mode").value;
  const layers = parseInt($("ai-gpu-layers").value, 10);
  status.textContent = "applying…";
  try {
    await post("/api/ai/gpu", { mode, layers });
    status.textContent = "applied — Ollama restarted";
    toast("GPU backend set to " + mode);
  } catch (e) {
    status.textContent = "failed: " + e.message;
    toast("GPU apply failed: " + e.message, true);
  }
});

$("ai-save").addEventListener("click", async () => {
  await post("/api/ai/config", { enabled: $("ai-enabled").checked, model: $("ai-model").value, noGpu: ($("ai-gpu-mode")?.value === "cpu") });
  toast("Saved — the mod reads it on next launch");
  refreshAIServer();
});
$("ai-test").addEventListener("click", async () => {
  showOut("testing " + ($("ai-model").value || "") + " …");
  const r = await post("/api/ai/test", { model: $("ai-model").value });
  showOut(r.ok ? `OK in ${r.ms} ms: "${r.reply}"` : `FAILED (${r.ms} ms): ${r.error}`);
});
$("ai-pull").addEventListener("click", () => {
  const model = $("ai-pull-model").value.trim();
  if (!model) { toast("Type a model name first", true); return; }
  showOut(`pulling ${model} …`);
  post("/api/ai/pull", { model });
});

/* ---------------- AI: model manager ---------------- */
let recommendedCache = null;

async function loadRecommendedModels() {
  const list = $("ai-models-list");
  if (!list) return;
  try {
    const r = await fetch("/api/ai/models/recommended");
    if (!r.ok) throw new Error("HTTP " + r.status);
    const data = await r.json();
    recommendedCache = data.models || [];
    await renderRecommendedModels();
  } catch (e) {
    list.innerHTML = `<div class="empty-state">Couldn't load models: ${esc(String(e))}</div>`;
  }
}

async function renderRecommendedModels() {
  const list = $("ai-models-list");
  if (!list) return;
  const models = recommendedCache || [];
  if (!models.length) {
    list.innerHTML = `<div class="empty-state">No recommended models.</div>`;
    return;
  }
  let installed = [];
  try {
    installed = await (await fetch("/api/ai/status")).then(r => r.json()).then(st => st.models || []);
  } catch {}
  list.innerHTML = models.map(m => {
    const isInstalled = m.installed || installed.includes(m.tag);
    const isActive = (S?.llm?.model === m.tag);
    const badges = [];
    if (isInstalled) badges.push(`<span class="badge-installed">installed</span>`);
    if (m.default) badges.push(`<span class="badge-tier">default</span>`);
    badges.push(`<span class="badge-size">${m.sizeGB} GB</span>`);
    const btn = isInstalled
      ? (isActive ? `<button class="btn ai-model-btn" disabled>Active</button>`
                  : `<button class="btn ai-model-btn" data-activate="${esc(m.tag)}">Set active</button>
                     <button class="btn danger ai-model-btn" data-delete="${esc(m.tag)}">Delete</button>`)
      : `<button class="btn-primary ai-model-btn" data-tag="${esc(m.tag)}">Install</button>`;
    return `
      <div class="ai-model-row${isActive ? " active" : ""}" data-tag="${esc(m.tag)}">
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
  list.querySelectorAll(".ai-model-btn[data-tag]").forEach(btn => {
    btn.addEventListener("click", async () => {
      btn.disabled = true; btn.classList.add("is-loading");
      showOut(`installing ${btn.dataset.tag} …`);
      try {
        await post("/api/ai/install", { model: btn.dataset.tag });
        toast("Install started — progress in Logs");
      } catch (e) {
        toast("Install failed: " + e.message, true);
        btn.disabled = false; btn.classList.remove("is-loading");
      }
    });
  });
  list.querySelectorAll(".ai-model-btn[data-activate]").forEach(btn => {
    btn.addEventListener("click", async () => {
      await post("/api/ai/config", { enabled: true, model: btn.dataset.activate, noGpu: ($("ai-gpu-mode")?.value === "cpu") });
      toast("Active model set");
      fetchState(); renderRecommendedModels();
    });
  });
  list.querySelectorAll(".ai-model-btn[data-delete]").forEach(btn => {
    btn.addEventListener("click", async () => {
      if (!confirm(`Delete ${btn.dataset.delete} from this machine?`)) return;
      try {
        await post("/api/ai/delete-model", { model: btn.dataset.delete });
        toast("Model deleted");
        renderRecommendedModels();
      } catch (e) { toast(e.message, true); }
    });
  });
}

$("ai-models-refresh").addEventListener("click", loadRecommendedModels);

/* ---------------- AI: playground ---------------- */
const pgHistory = [];

$("pg-send").addEventListener("click", sendPlayground);
$("pg-input").addEventListener("keydown", e => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); sendPlayground(); } });
$("pg-clear").addEventListener("click", () => { pgHistory.length = 0; renderPlayground(); });

async function sendPlayground() {
  const msg = $("pg-input").value.trim();
  if (!msg) return;
  $("pg-input").value = "";
  pgHistory.push({ role: "user", msg });
  renderPlayground();
  const btn = $("pg-send");
  btn.disabled = true; btn.classList.add("is-loading");
  try {
    const r = await post("/api/ai/chat", { message: msg });
    if (r.ok) {
      pgHistory.push({ role: "bot", msg: r.reply, ms: r.ms, tokens: r.tokens });
    } else {
      pgHistory.push({ role: "error", msg: r.error || "request failed" });
    }
  } catch (e) {
    pgHistory.push({ role: "error", msg: e.message });
  }
  btn.disabled = false; btn.classList.remove("is-loading");
  renderPlayground();
}

function renderPlayground() {
  const box = $("pg-thread");
  if (!pgHistory.length) {
    box.innerHTML = `<div class="empty-state">No messages yet. Say something to the assistant.</div>`;
    $("pg-stats").textContent = "";
    return;
  }
  box.innerHTML = pgHistory.map(m => {
    if (m.role === "user") return `<div class="pg-msg user">${esc(m.msg)}</div>`;
    if (m.role === "error") return `<div class="pg-msg error">${esc(m.msg)} <button class="linkish pg-retry">Retry</button></div>`;
    return `<div class="pg-msg bot">${esc(m.msg)}<span class="meta">${m.ms} ms · ~${m.tokens} tokens</span></div>`;
  }).join("");
  box.scrollTop = box.scrollHeight;
  const last = [...pgHistory].reverse().find(m => m.ms);
  if (last) $("pg-stats").textContent = `last reply: ${last.ms} ms · ~${last.tokens} tokens`;
  box.querySelectorAll(".pg-retry").forEach(btn => {
    btn.addEventListener("click", () => {
      const prev = [...pgHistory].reverse().find(m => m.role === "user");
      if (prev) { $("pg-input").value = prev.msg; sendPlayground(); }
    });
  });
}
renderPlayground();

$("ai-prompt-toggle").addEventListener("click", async () => {
  const el = $("ai-prompt-preview");
  el.classList.toggle("hidden");
  if (!el.classList.contains("hidden")) {
    try {
      const r = await (await fetch("/api/ai/prompt-preview")).json();
      el.textContent = `--- system ---\n${r.systemPrompt}\n\n--- player instructions ---\n${r.userPreamble || "(none)"}\n\n--- endpoint / model ---\n${r.endpoint} · ${r.model}`;
    } catch (e) { el.textContent = "preview failed: " + e.message; }
  }
});

/* ---------------- AI: instructions editor ---------------- */
let instrLoaded = false;
async function initInstructions() {
  if (instrLoaded) return;
  instrLoaded = true;
  try {
    const d = await (await fetch("/api/ai/instructions")).json();
    $("instr-text").value = d.userPreamble || "";
    updateInstrCount();
  } catch {}
}
function updateInstrCount() {
  const n = $("instr-text").value.length;
  $("instr-count").textContent = `${n} / 2000`;
  $("instr-save").disabled = n > 2000 || n === lastSavedInstrLen;
}
let lastSavedInstrLen = -1;
$("instr-text").addEventListener("input", updateInstrCount);
$("instr-text").addEventListener("focus", initInstructions);
$("instr-save").addEventListener("click", async () => {
  try {
    const r = await post("/api/ai/instructions", { userPreamble: $("instr-text").value });
    $("instr-status").textContent = `saved (${r.chars}/2000)`;
    lastSavedInstrLen = $("instr-text").value.length;
    updateInstrCount();
    toast("Instructions saved");
  } catch (e) { $("instr-status").textContent = e.message; }
});
document.querySelectorAll("[data-preset]").forEach(btn => {
  btn.addEventListener("click", () => {
    $("instr-text").value = btn.dataset.preset;
    updateInstrCount();
  });
});

/* ---------------- AI: tier + diagnostics ---------------- */
async function renderCapability(force) {
  try {
    const c = await (await fetch("/api/ai/capability")).json();
    $("ai-tier").textContent = c.tier;
    $("ai-tier-next").textContent = c.nextTier;
    $("ai-tier-list").innerHTML = (c.unlocks || []).map(u => `<li>${esc(u)}</li>`).join("");
    const rows = $("ai-diag-rows");
    rows.innerHTML = (c.checks || []).map(chk =>
      `<div class="diag-row ${chk.ok ? "ok" : "bad"}"><span>${esc(chk.label)}</span><span class="state">${chk.ok ? "OK" : `<span class="fix">${esc(chk.fix)}</span>`}</span></div>`).join("");
  } catch {}
}

/* ---------------- settings ---------------- */
function renderSettings() {
  const s = S.settings || {};
  $("set-ram").value = s.ramMB || 4096;
  $("ram-label").textContent = ((s.ramMB || 4096) / 1024).toFixed(1).replace(/\.0$/, "") + " GB";
  $("set-java").value = s.javaPath || "";
  $("set-jvmargs").value = s.extraJvmArgs || "";
  $("set-clientid").value = s.customMsClientId || "";
  if (document.activeElement !== $("set-curseforge")) $("set-curseforge").value = "";
  if (navigator.deviceMemory || navigator.hardwareConcurrency) {
    const suggest = Math.min(8192, Math.max(2048, Math.round((navigator.deviceMemory || (navigator.hardwareConcurrency * 1.5)) * 512)));
    $("ram-suggest").textContent = `suggested: ${(suggest / 1024).toFixed(1).replace(/\.0$/, "")} GB`;
  }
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
  toast("Settings saved"); fetchState();
});

/* repair: hash-verify every stage, re-download what's broken */
$("btn-repair").addEventListener("click", async () => {
  const btn = $("btn-repair");
  btn.disabled = true; btn.classList.add("is-loading"); btn.textContent = "Verifying…";
  try {
    await post("/api/game/prepare", {});
    toast("Repair started — broken files re-download");
    const poll = setInterval(async () => {
      const g = S?.game || {};
      btn.textContent = g.stage ? `verifying: ${g.stage} ${g.done || 0}/${g.total || "?"}` : "Verifying…";
      if (g.status === "idle" && (g.stage === "ready" || g.error)) {
        clearInterval(poll);
        btn.disabled = false; btn.classList.remove("is-loading"); btn.textContent = "Repair instance";
        toast(g.error ? "Repair failed: " + g.error : "Instance verified");
      }
    }, 1000);
  } catch (e) {
    btn.disabled = false; btn.classList.remove("is-loading"); btn.textContent = "Repair instance";
    toast("Repair failed: " + e.message, true);
  }
});

/* ---------------- logs ---------------- */
document.querySelectorAll("#log-filters .filter").forEach(btn => {
  btn.addEventListener("click", () => {
    document.querySelectorAll("#log-filters .filter").forEach(b => b.classList.remove("active"));
    btn.classList.add("active");
    logFilter = btn.dataset.f;
    renderLogFull(true);
  });
});
$("log-clear").addEventListener("click", () => { logs.length = 0; renderLogFull(true); });
$("log-copy").addEventListener("click", async () => {
  const visible = logFilter === "ALL" ? logs : logs.filter(l => l.level === logFilter);
  await copyText(visible.map(l => l.level + " " + l.msg).join("\n"));
  toast(`Copied ${visible.length} lines`);
});
$("log-copy-errors").addEventListener("click", async () => {
  try {
    const r = await fetch("/api/logs/recent?level=ERROR&limit=20");
    if (!r.ok) throw new Error("HTTP " + r.status);
    const data = await r.json();
    await copyText((Array.isArray(data) ? data : []).join("\n"));
    toast(`Copied ${data.length || 0} error lines`);
  } catch (e) {
    toast("Copy failed: " + e.message, true);
  }
});

async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
  } catch {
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
  $("log-mini").textContent = tail.map(l => l.msg).join("\n");
  $("log-mini").scrollTop = $("log-mini").scrollHeight;
}
function renderLogFull(force) {
  const el = $("log-full");
  const visible = logFilter === "ALL" ? logs : logs.filter(l => l.level === logFilter);
  el.innerHTML = visible.map((l, idx) => {
    const copyBtn = (l.level === "ERROR" || l.level === "WARN" || l.level === "FAIL")
      ? `<button class="log-line-copy" data-idx="${idx}">copy</button>`
      : "";
    return `<div class="log-line l-${l.level}" data-idx="${idx}"><span class="l-${l.level}">${esc(l.msg)}</span>${copyBtn}</div>`;
  }).join("");
  el.querySelectorAll(".log-line-copy").forEach(btn => {
    btn.addEventListener("click", async (ev) => {
      ev.stopPropagation();
      const idx = parseInt(btn.dataset.idx, 10);
      const l = visible[idx];
      if (!l) return;
      await copyText(l.level + " " + l.msg);
      toast("Copied 1 line");
    });
  });
  if ($("autoscroll").checked || force) el.scrollTop = el.scrollHeight;
}

/* ---------------- nav ---------------- */
document.querySelectorAll(".nav-item").forEach(btn => {
  btn.addEventListener("click", () => switchView(btn.dataset.view));
});
function switchView(name) {
  document.querySelectorAll(".nav-item").forEach(b => b.classList.toggle("active", b.dataset.view === name));
  document.querySelectorAll(".view").forEach(v => v.classList.toggle("active", v.dataset.view === name));
  if (name === "logs") renderLogFull(true);
  if (name === "ai") { initAI(); loadRecommendedModels(); refreshAIServer(); initInstructions(); renderCapability(); }
  if (name === "mods") loadInstalledMods();
  if (name === "wizard") runWizardChecks();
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
  if (!el) return;
  el.textContent += (el.textContent ? "\n" : "") + text;
  el.classList.remove("hidden");
  el.scrollTop = el.scrollHeight;
}
