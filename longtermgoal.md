# VOIDFALL — Long-Term Goal: Standalone Client Conversion

> **Status:** Planning Phase — **launcher SCAFFOLDED (Aug 25): `launcher/main.go` (stdlib-only Go, manifest→libraries→assets→KnotClient launch, instance isolation, LLM toggle) + `authlib-wrapper/AuthHelper.java`. Needs Go toolchain + loader/API jars in `launcher/libs/` to build.**
> **PALETTE CORRECTION (THE BLACK LOCK):** the navy values below (`#0a0a1e`, `#16213e`) are OBSOLETE — superseded by THEME.md v2.1. Launcher + any new surface uses: true black `#000000` bg, `#050507` panels, cyan `#00d4aa` (the only color), neutral grays, `#f2f2f2` text.
> **Phase 4 (in-game theme overhaul) below is SHIPPED** — see VISUAL_OVERHAUL.md (v1) + VISUAL_ROADMAP.md (successor).
> **Related:** `roadmap_v2.md` (current mod implementation roadmap)
> **Target:** Transform from Fabric mod → Distributable standalone client

---

## EXECUTIVE SUMMARY

Voidfall Client currently exists as a **Fabric mod** (mod JAR loaded by Fabric Loader). The long-term vision is a **standalone client** — a custom launcher + patched Minecraft that users download and run directly, no separate Fabric installation needed.

This document outlines the strategy, technical approaches, and engineering specs. Time estimates removed per request — focus is on scope and dependencies.

---

## THREE CONVERSION APPROACHES

### Approach A: Custom Launcher + Runtime Patching (RECOMMENDED)
**How it works:**
1. User downloads **Voidfall Launcher** (Electron/Tauri/Go app)
2. Launcher downloads vanilla Minecraft + libraries from Mojang manifest
3. On launch: Launcher applies **MixinBootstrap** + injects Voidfall Client classes into classpath
4. Game starts with Voidfall Client already loaded

**Pros:**
- Legal: Distributes launcher, not modified Minecraft JARs
- Updates: Only rebuild launcher + mod JAR, not full client
- Compatibility: Works with any MC version Fabric supports
- Anti-cheat: Harder to fingerprint than rebuilt JAR

**Cons:**
- Complex launcher development
- Mixin bootstrap timing is tricky
- Must handle Microsoft auth in launcher

**Examples:** Impact Client, Meteor Client, Wurst Client

---

### Approach B: Fabric Installer Profile + Bundled Distribution
**How it works:**
1. Use Fabric's official installer to create a pre-configured profile
2. Bundle Voidfall Client mod JAR in `mods/`
3. Distribute as custom `.minecraft` folder zip or launcher that runs `java -jar fabric-installer.jar -profile voidfall`

**Pros:**
- Simplest to implement
- Zero launcher code needed
- Uses official Fabric tooling

**Cons:**
- User still sees "Fabric" branding
- Less professional feel
- Harder to monetize/brand
- Fabric installer UI shows on first run

---

### Approach C: Fork & Rebuild (Source-Level Patch)
**How it works:**
1. Fork Minecraft client source (via Yarn mappings)
2. Apply Voidfall Client changes directly to source files
3. Build custom `voidfallclient-1.21.1.jar` replacing `client.jar`
4. Distribute custom JAR + custom launcher

**Pros:**
- Maximum control — no mod loader overhead
- Can modify core classes directly (no mixin limits)
- Smallest runtime footprint
- True "client" feel

**Cons:**
- Massive maintenance burden — re-patch every MC version
- Legal risk — distributing modified `client.jar` violates Mojang EULA
- Merge conflicts with upstream
- No Fabric API — must reimplement all APIs used

---

### Approach D: Embedded Fabric Loader + Native Bootstrap (RECOMMENDED v2)
**How it works:**
1. **Native launcher** (Go/Rust, ~2MB) handles: Microsoft auth (via `authlib`), manifest fetch, library download, JVM arg construction
2. **Embedded Fabric Loader** — bundle `fabric-loader-0.16.x.jar` as a **library dependency**, not a separate install. Launcher constructs classpath programmatically:
   ```
   classpath = client.jar + libraries/* + fabric-loader.jar + voidfall-client.jar + fabric-api.jar
   mainClass = net.fabricmc.loader.impl.launch.knot.KnotClient
   ```
3. **Zero Fabric UI** — `KnotClient` launches directly, no installer, no profile selection screen. User sees only Voidfall splash.
4. **Mixin bootstrap** — Fabric Loader handles this internally via `KnotClassDelegate`. No manual `MixinBootstrap.init()` needed.
5. **Instance isolation** — Each profile = separate `gameDir` (`instances/{name}/`) with own `mods/`, `config/`, `saves/`.
6. **Updates** — Launcher checks `api.voidfall.client/updates/stable.json`, downloads new `voidfall-client.jar` + `fabric-api.jar` only (delta), replaces in `instances/{name}/mods/`.

**Pros:**
- **Legal**: Distributes launcher + mod JARs, never modified `client.jar`
- **Zero Fabric branding**: `KnotClient` shows "Voidfall Client" in window title (set via `-Dfabric.loader.brand=Voidfall`)
- **Simple launcher**: ~500 lines Go/Rust for auth + manifest + process spawn. No Electron/Tauri bloat.
- **Auth handled properly**: Uses `com.mojang:authlib` (Minecraft's own library) via embedded JVM call or shell-out to `java -cp authlib.jar com.mojang.authlib...` — no reimplementing OAuth.
- **Mixin timing solved**: Fabric Loader's `KnotClient` does it correctly; we just launch it.
- **Maintenance**: Only update `fabric-loader.jar` + `fabric-api.jar` when MC version changes (same as mod dev).
- **Anti-cheat**: Same fingerprint as any Fabric mod (indistinguishable from manual install).
- **Single binary**: Launcher + embedded JRE (via `jpackage` or `jlink` minimal) = one `.exe`/`.app`/`.AppImage`.

**Cons:**
- Must bundle `fabric-loader.jar` + `fabric-api.jar` + dependencies (~15MB total)
- Launcher must parse Fabric Loader's `fabric.mod.json` entrypoints to construct correct classpath order
- Native launcher adds Go/Rust build step (but only ~200 lines)

**Key Insight**: Fabric Loader **is a library**. `KnotClient` is just a main class that:
1. Reads `fabric.mod.json` from mod JARs
2. Builds mixin config
3. Transforms classes
4. Delegates to Minecraft's `Main`

We don't need the Fabric *installer* — we just need the *loader JAR* on classpath.

**Minimal Launcher Pseudocode (Go):**
```go
func main() {
    // 1. Auth (shell out to Java authlib — 3 lines)
    token := runJavaAuthlib(clientID, redirectURI)
    
    // 2. Manifest -> download client.jar + libraries (parallel, 8 workers)
    version := resolveVersion("1.21.1")
    downloadLibraries(version.Libraries)
    downloadClientJar(version.ClientURL)
    
    // 3. Build classpath
    cp := []string{
        "versions/1.21.1/client.jar",
        "libraries/*",           // all downloaded libs
        "loader/fabric-loader-0.16.5.jar",
        "mods/voidfall-client-4.0.0.jar",
        "mods/fabric-api-0.105.0+1.21.1.jar",
    }
    
    // 4. Launch KnotClient with Voidfall branding
    args := []string{
        "-Xmx2G", "-Xms512M",
        "-Dfabric.loader.brand=Voidfall",
        "-Dfabric.loader.version=0.16.5",
        "-cp", strings.Join(cp, ":"),
        "net.fabricmc.loader.impl.launch.knot.KnotClient",
        "--username", token.Username,
        "--uuid", token.UUID,
        "--accessToken", token.AccessToken,
        "--version", "Voidfall-4.0.0",
        "--gameDir", "instances/default",
        "--assetsDir", "assets",
        "--assetIndex", "1.21",
        "--userType", "msa",
        "--versionType", "release",
    }
    exec.Command("java", args...).Run()
}
```

**Authlib Integration (3 lines Java, called from Go):**
```java
// AuthHelper.java — compiled into tiny authlib-wrapper.jar
public class AuthHelper {
    public static void main(String[] args) throws Exception {
        // Uses com.mojang.authlib — same as Minecraft
        AuthenticationService service = new AuthenticationService();
        UserAuthentication auth = service.createUserAuthentication(Agent.MINECRAFT);
        auth.setCredentials(args[0], args[1]); // email, password OR refresh token
        auth.logIn();
        System.out.println(auth.getSelectedProfile().getId() + "|" + 
                          auth.getSelectedProfile().getName() + "|" + 
                          auth.getAuthenticatedToken());
    }
}
```
Launcher calls: `java -cp authlib.jar:authlib-wrapper.jar AuthHelper <email> <password>` → parses stdout.

**No Electron. No Tauri. No MixinBootstrap. No Fabric Installer. Just: Native Launcher → Authlib → KnotClient.**

---

## NAME CHANGE NOTICE

> This document was created during a project rename from "Void Client" to "Voidfall Client". "Void" refers to the original Fabric mod implementation (see `roadmap_v2.md`), while "Voidfall" refers to the new standalone client conversion project.

---

## VOID THEMED UI/UX DESIGN SYSTEM

### Visual Identity
| Attribute | Specification |
|-----------|---------------|
| **Primary Color** | `#0a0a1e` — Deep space navy |
| **Secondary Color** | `#16213e` — Midnight blue |
| **Accent Color** | `#00d4aa` — Cyan / electric teal |
| **Accent Glow** | `rgba(0, 212, 170, 0.4)` — Neon outline |
| **Text Primary** | `#f8f9fa` — Off-white |
| **Text Secondary** | `#8b9aad` — Muted cyan |
| **Error** | `#ff5f57` |
| **Success** | `#00e676` |
| **Background Blur** | `rgba(10, 10, 30, 0.7)` |
| **Border Color** | `rgba(0, 212, 170, 0.2)` |

### Typography
| Element | Font | Size | Weight |
|---------|------|------|--------|
| Display / Headers | Space Grotesk | 28-48px | 700-900 |
| Body / UI Text | Inter | 14px | 400-500 |
| Small / Caption | Inter | 12px | 400 |
| Monospace / Coords | Fira Code | 11px | 400 |

---

## LAUNCHER ENGINEERING SPEC — APPROACH A DEEP DIVE

This is the actual engineering work stripped of CSS fluff.

### 1. Version Manifest & Asset Pipeline
| Task | Detail |
|------|--------|
| Manifest fetch | Fetch `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json`, parse versions, filter releases/snapshots |
| Version JSON resolve | For selected version (e.g. 1.21.1), fetch `version.json` URL, parse `downloads.client`, `libraries`, `assetIndex` |
| Library download | Download all `libraries[]` where `rules` allow (OS check), verify SHA1, store in `libraries/` |
| Asset download | Download `assetIndex` JSON, then parallel download all objects to `assets/objects/{hash[0:2]}/{hash}` with 8 concurrent workers |
| Native extraction | Extract `natives` classifiers for OS (windows/linux/osx) to `natives/{version}/` |
| Client JAR fetch | Download `downloads.client.url` to `versions/{version}/client.jar` |
| Incremental update | Check SHA1/size before re-download, delta patch if only few libs changed |

### 2. Microsoft Authentication (via authlib wrapper)
| Task | Detail |
|------|--------|
| Authlib wrapper | 50-line Java class `AuthHelper` using `com.mojang:authlib` — same library Minecraft uses |
| Launcher auth flow | Shell out: `java -cp authlib.jar:authlib-wrapper.jar AuthHelper <email> <password>` → parse stdout (UUID|username|token) |
| Token cache | Store `access_token`, `refresh_token`, `expires_at` in `launcher/accounts.json` encrypted via OS keychain (Go: `keyring` / Rust: `keyring`) |
| Auto-refresh | Background goroutine refreshes 5 min before expiry, updates cache |
| Offline fallback | If refresh fails, show re-login prompt in TUI, don't crash |

### 3. Classpath Construction & Launch (KnotClient)
| Task | Detail |
|------|--------|
| Fabric Loader bundling | Bundle `fabric-loader-0.16.5.jar` + `fabric-api-0.105.0+1.21.1.jar` in `launcher/resources/` |
| Classpath construction | `client.jar + libraries/* + fabric-loader.jar + voidfall-client.jar + fabric-api.jar` — order matters |
| Launch | `java -Dfabric.loader.brand=Voidfall -cp <classpath> net.fabricmc.loader.impl.launch.knot.KnotClient [args]` |
| JVM args | `-Xmx2G -Xms512M -Dfabric.skipMcProvider=true` + OS-specific `-XstartOnFirstThread` (macOS) |
| Process spawn | `exec.Command` with stdout/stderr piped to TUI log pane, handle crash via exit code |
| Instance isolation | Each profile = separate `gameDir` (`instances/{name}/` with `mods/`, `config/voidfall/`, `saves/`) |

### 4. Launcher UI — TUI (Terminal UI) — `bubbletea` (Go) / `ratatui` (Rust)
| Screen | Components | Behavior |
|--------|------------|----------|
| Splash | Voidfall logo (ASCII), progress bar, version | Shows during manifest fetch + auth refresh (0-3s), auto-advances |
| Main | Tab bar: [Instances] [Accounts] [Settings] [LLM] [Logs] | Tab/Shift-Tab to navigate, Enter to select, q/Ctrl+C to quit |
| Instances | List: version, instance name, last played, RAM, [Play] [Edit] [Delete] | ↑/↓ to select, Enter=Play, e=Edit, d=Delete, n=New |
| Accounts | List: username, skin head (ASCII), status, [Login] [Logout] | Enter=Login (opens browser for Microsoft OAuth), d=Logout |
| Settings | Java path, RAM slider, JVM args editor, theme toggle, reduce-motion | Java picker validates `java -version` contains `21`, fallback to bundled JRE |
| **LLM (AI Model)** | **Toggle: [Enabled] [Disabled]**, Model dropdown: `qwen2.5:1.5b` / `llama3.2:3b` / `mistral:7b` / `custom`, Endpoint `localhost:11434`, Test button | **Writes `config/voidfall/llm.json`** — mod reads on startup. If disabled, **zero LLM overhead**. Test button pings Ollama `/api/tags`. |
| Logs | Real-time stdout/stderr from game process, filter: [All] [Error] [Warn] [Info] | Auto-scroll, pause on keypress, save to `logs/launcher.log` |

**TUI Theming (matches Voidfall palette):**
- Background: `#0a0a1e`, Foreground: `#f8f9fa`, Accent: `#00d4aa`, Muted: `#8b9aad`
- Selected item: `bg:#00d4aa fg:#0a0a1e`, Border: `#00d4aa`, Focus ring: `#00d4aa`
- Progress bar: `████████░░` accent fill, muted remainder
- Animations: pulse glow on focused element, disabled when `prefers-reduced-motion`

### 5. Update & Distribution
| Task | Detail |
|------|--------|
| Update channel | Launcher checks `https://api.voidfall.client/updates/{channel}.json` (stable/beta/nightly) with `version`, `changelog`, `downloadUrl`, `sha256` |
| Delta patch | Simple JAR replacement — download new `voidfall-client.jar` only, verify sha256, replace in `mods/` |
| Installer | **`jpackage`** (JDK built-in): Windows `.exe` (MSI), macOS `.dmg`/`pkg`, Linux `.deb`/`.rpm`/`.AppImage` — code signing via `jpackage` args |
| JRE bundling | Bundle Temurin JRE 21 per-OS via `jlink` minimal (`java.base, java.desktop, java.logging, java.net.http, jdk.crypto.ec, jdk.unsupported`) — ~55MB compressed |
| Auto-launch | Optional `launch --minimize` flag for "Play" that hides launcher after game starts |

### 6. First-Run Setup Wizard (Ollama + Model Auto-Install)
| Step | Detail |
|------|--------|
| **1. Detect Ollama** | On first launch, check `ollama --version` in PATH. If found, skip to step 4. |
| **2. Offer Install** | TUI dialog: "Voidfall AI needs Ollama for local LLM. Install now? [Yes] [No, skip AI] [Custom path]" |
| **3. Download & Install Ollama** | **Windows**: Download `https://ollama.com/download/OllamaSetup.exe` → silent install `/S` → add to PATH. **macOS**: `brew install ollama` (if Homebrew) or download `.dmg` → mount → copy to `/Applications`. **Linux**: `curl -fsSL https://ollama.com/install.sh \| sh` (official script). Show spinner + progress. |
| **4. Start Ollama Service** | `ollama serve` in background (Windows: service, macOS/Linux: launchd/systemd/user service). Wait for `http://localhost:11434/api/tags` 200 OK (max 10s). |
| **5. Pull Default Model** | TUI: "Downloading `qwen2.5:1.5b` (~1.1GB)..." — `ollama pull qwen2.5:1.5b` with streaming progress (parse JSON lines: `{"status":"downloading","completed":123456,"total":1123456789}`). Show `████████░░ 42% 480MB/1.1GB 12MB/s`. |
| **6. Verify** | `ollama run qwen2.5:1.5b "test"` → expect JSON response. Write `config/voidfall/llm.json`: `{enabled:true, model:"qwen2.5:1.5b", endpoint:"http://localhost:11434"}`. |
| **7. Complete** | "Setup complete! AI features ready." → Auto-advance to Main TUI. |

**Ollama Install Details per OS:**
| OS | Method | Silent? | Path Added? |
|----|--------|---------|-------------|
| Windows | `OllamaSetup.exe /S` | Yes | Yes (installer does it) |
| macOS (Homebrew) | `brew install ollama` | Yes | Yes |
| macOS (no Homebrew) | Download `.dmg`, `hdiutil attach`, `cp -R /Volumes/Ollama/Ollama.app /Applications/` | Manual click | Launcher adds `/Applications/Ollama.app/Contents/Resources` to PATH |
| Linux | `curl -fsSL https://ollama.com/install.sh \| sh` | Yes | Yes (script does it) |

**Fallbacks:**
- User clicks "No, skip AI" → `llm.json` = `{enabled:false}` → mod runs with zero LLM overhead
- User provides custom Ollama path → launcher validates `ollama --version` works
- Download fails → retry 3x, then offer "Retry" / "Skip AI" / "Open ollama.com in browser"
- No internet → "Offline mode: AI disabled" → `llm.json` = `{enabled:false}`

**Post-Setup (LLM Screen in TUI):**
- Toggle shows current status: `[Enabled] qwen2.5:1.5b ✓` or `[Disabled]`
- "Change Model" button → re-runs step 5 for selected model
- "Reinstall Ollama" button → re-runs steps 2-4
- "Open Logs" → shows `~/.ollama/logs/` or `%USERPROFILE%\.ollama\logs\`

---

## IN-GAME UI THEMING

### Voidfall Client HUD Override
| Element | Default → Voidfall Themed |
|---------|----------------------|
| Crosshair | Cyan glow border + tiny central dot |
| Hotbar | Black background + teal accent on selected slot |
| Hotbar Slot | `rgba(0, 212, 170, 0.1)` fill + white border |
| Experience Orb | Teal sparkles instead of green |
| Food Bar | Darker gradient, teal when hungry |
| Health Bar | `rgba(255, 95, 87, 0.3)` gradient + cyan overlay |
| Chat Messages | `[Void]` prefix in cyan |
| Action Bar | Centered teal text with background gradient |

### Module List UI
- Cards with `rgba(10,10,30,0.7)` + `border 1px rgba(0,212,170,0.2)` + `backdrop-filter blur(10px)` + hover `border 0.4` + `shadow 0 4px 20px rgba(0,212,170,0.1)`
- Enable: pulse teal→green, slide-in from right. Disable: fade + shrink left. Config change: shake 0.2s + border flash
- Tooltip: `rgba(0,0,0,0.85)` + `border rgba(0,212,170,0.3)` + `radius 6px` + `padding 12/8`

---

## WIDGET DESIGN LIBRARY

| Variant | Background | Text | Border | Hover |
|---------|-----------|------|--------|-------|
| Primary | `rgba(0, 212, 170, 0.2)` | `#00d4aa` | `1px solid #00d4aa` | `rgba(0,212,170,0.3)` |
| Secondary | `rgba(255,255,255,0.05)` | `#8b9aad` | `1px solid rgba(255,255,255,0.1)` | `rgba(255,255,255,0.1)` |
| Danger | `rgba(255,95,87,0.1)` | `#ff5f57` | `1px solid #ff5f57` | `rgba(255,95,87,0.2)` |
| Success | `rgba(0,230,118,0.1)` | `#00e676` | `1px solid #00e676` | `rgba(0,230,118,0.2)` |

Input: `background rgba(0,0,0,0.5)` + `border 1px rgba(255,255,255,0.1)` + focus `border #00d4aa` + `box-shadow 0 0 0 3px rgba(0,212,170,0.1)`

Animations (all respect `prefers-reduced-motion`):
- Pulse glow: `box-shadow 0 0 10px → 25px` 2s ease-in-out infinite
- Hover ripple: width 0→100% + opacity 1→0 0.6s ease-out
- Starfield/grid/hexagon: translate/rotate 15-20s linear — reduce to opacity fade when motion disabled
- Toast: slide up + fade in, auto-dismiss 3s with progress bar, hover pause

---

## ACCESSIBILITY

| Concern | Solution |
|---------|----------|
| Low vision | Minimum contrast 4.5:1 (ours: 6.2:1) |
| Motion sensitivity | `prefers-reduced-motion` disables non-essential |
| Color blindness | Icons + text alongside color |
| Keyboard nav | All elements Tab-reachable, visible focus ring |
| Screen readers | Semantic HTML, ARIA labels |

---

## IMPLEMENTATION PRIORITY (Approach D — TUI Launcher)

| Component | Priority | Depends On |
|-----------|----------|------------|
| Voidfall color palette + typography | High | None |
| Native launcher scaffold (Go/Rust) + `bubbletea`/`ratatui` | High | None |
| Manifest fetch + library download pipeline | High | Launcher scaffold |
| Authlib wrapper (Java, 50 lines) | High | Launcher scaffold |
| Microsoft auth via authlib wrapper | High | Authlib wrapper |
| Classpath construction + KnotClient launch | High | Manifest + auth done |
| **TUI screens: Splash, Main, Instances, Accounts, Settings** | High | Design system |
| **LLM/AI Model screen: toggle, model selector, endpoint, test button** | High | Design system + config schema |
| **First-run setup wizard: Ollama detect → install → serve → pull model → verify** | High | LLM screen + design system |
| Instance management + JRE bundling (`jpackage`) | Medium | Launch pipeline |
| Module list theming (in-game) | Medium | Mod core UI work |
| Tooltip redesign | Medium | Module settings |
| In-game HUD override | Medium | Mod rendering |
| Update channel + simple JAR replacement | Medium | Distribution |
| Website landing page | Low | Launch near end |
| Accessibility (reduce motion) | Medium | All UI components |

Order: Launcher scaffold → manifest → authlib wrapper → KnotClient launch → TUI screens (incl. LLM) → in-game theming once mod core stable, website last.

---

## SUCCESS CRITERIA

**Phase 1 (Launcher MVP — Approach D, TUI):**
- [ ] Native launcher (Go/Rust + `bubbletea`/`ratatui`) builds single binary for Windows/Linux/macOS
- [ ] Manifest fetch + library download + client JAR download works for 1.21.1
- [ ] Authlib wrapper compiles; Microsoft auth via `java -cp authlib.jar:wrapper.jar AuthHelper` works
- [ ] Game launches via `KnotClient` with constructed classpath (no manual Fabric install)
- [ ] Window title shows "Voidfall Client" (via `-Dfabric.loader.brand=Voidfall`)
- [ ] TUI screens render: Splash → Main (tabs: Instances, Accounts, Settings, **LLM**, Logs)
- [ ] **LLM screen: toggle enables/disables AI, model dropdown (qwen2.5:1.5b / llama3.2:3b / mistral:7b / custom), endpoint config, test button pings Ollama**
- [ ] **LLM toggle writes `config/voidfall/llm.json`; mod reads on startup — if disabled, zero LLM overhead**
- [ ] **First-run setup wizard: detects Ollama, installs if missing (Windows .exe / macOS brew/.dmg / Linux install.sh), starts `ollama serve`, pulls `qwen2.5:1.5b` with progress bar, verifies, writes `llm.json`**
- [ ] Color palette applied consistently in TUI
- [ ] Primary animations work (pulse, hover ripple, loading)
- [ ] Reduced-motion fallback works

**Phase 2 (In-Game Theming + Distribution):**
- [ ] HUD elements styled with voidfall colors
- [ ] Module list has voidfall-themed cards/buttons
- [ ] Tooltips correct styling
- [ ] Module enable/disable has animation
- [ ] Instance isolation (multiple profiles don't share mods/config)
- [ ] `jpackage` installer signed + JRE bundled + works on clean machine without Java
- [ ] Update channel delivers new mod JAR without full reinstall (simple replacement)
- [ ] No FPS impact from UI (<1% drop)

**Phase 3 (Polish):**
- [ ] All widget variants
- [ ] Notification toasts with progress bar
- [ ] Website landing page
- [ ] Full accessibility audit passed
- [ ] User can toggle voidfall theme on/off

---

---

## PHASE 4 — VOIDFALL THEME & UX OVERHAUL (In-Game)

| Task | DoD |
|------|-----|
| **Voidfall Texture Pack** — Full resource pack: custom item/block textures, GUI sprites, font, particles, sky, UI elements in voidfall palette (`#0a0a1e` bg, `#00d4aa` accent, `#16213e` panels). Auto-loaded via launcher. | Pack loads, all vanilla textures replaced, no pink/black missing |
| **Tab Menu HUD Integration** — Move HUD toggle + active modules display to pause/tab menu overlay. Press `Tab` → shows active modules, safety status, session stats in voidfall theme. Press `V` → opens full UI. | Tab menu shows modules + safety + session, voidfall themed |
| **HUD Overhaul v2** — Animated panels with voidfall glow/pulse, safety indicator (CRITICAL/HIGH/MED/SAFE pulsing), session mini (time + diamonds/blocks), player stats (HP/hunger/XP/armor) with animated bars. Draggable via `/voidfall hud`. | All panels animate, safety pulses, drag works, persists |
| **Main UI v2** — Voidfall grid + particles, animated title glow, slide-in entrance, 6 main buttons with hover glow, 4 quick presets (PvP/Mining/Farm/Stop), animated status bar (safety + active count + TPS). | All animations smooth, presets work, status bar updates |
| **ModuleListUI v2** — Category cards with progress bars, animated toggle switches (slide + glow), expandable settings panel, search with highlight, favorites tab, dependency icons. | Toggles animate, search highlights, favorites persist |
| **Wand & Blueprint UI** — Voidfall wand model/texture, preview ghost blocks with animated outline, rotate/mirror/elevate preview, material collection list. | Wand is voidfall themed, preview animates |
| **Command Updates** — `/voidfall` opens UI, `/voidfall preset pvp|mining|farm|stop`, `/voidfall wand` gives Voidfall Wand (custom model), `/voidfall hud` opens editor. Help text updated. | All commands work, help text accurate |

---

*Last updated: August 2026 — Added Phase 4 (Voidfall Theme & UX Overhaul): texture pack, tab menu HUD, HUD v2, Main UI v2, ModuleListUI v2, Wand/Blueprint UI, command updates. roadmap_v4.md Phases 13-14 added. Version: 4.0.0-b13 `gradle.properties:7`*
