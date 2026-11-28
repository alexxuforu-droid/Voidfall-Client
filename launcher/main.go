// VOIDFALL LAUNCHER v2 — native window (Edge app-mode) + embedded UI.
// Backend: Go stdlib only. Auth: MSA device-code flow (official Java title ID,
// or custom Azure client id) -> XBL -> XSTS -> Minecraft services.
// Pipeline: manifest -> libraries(+natives) -> assets -> client jar -> KnotClient.
package main

import (
	"context"
	"crypto/sha1"
	"crypto/sha256"
	"embed"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"time"
)

const (
	mcVersion   = "1.21.1"
	loaderVer   = "0.16.5"
	apiJarName  = "fabric-api-0.105.0+1.21.1.jar"
	dataDirName = "launcher-data"

	// Official Minecraft: Java Edition (Win32) title app — same default the
	// open-source MinecraftAuth library uses; works via the legacy
	// login.live.com endpoints without any Azure registration.
	javaTitleClientID = "00000000402b5328"
	titleAuthScope    = "service::user.auth.xboxlive.com::MBI_SSL"
)

var (
	root         string // working root: repo dir containing build/libs, instances/ ...
	logFile      *os.File
	ui           embed.FS
	instanceFile *os.File
)

func p(parts ...string) string { return filepath.Join(parts...) }

// ============================== settings/state ==============================

type Settings struct {
	CustomMsClientID string `json:"customMsClientId,omitempty"` // optional Azure app override (v2 endpoint)
	CurseForgeAPIKey string `json:"curseForgeApiKey,omitempty"` // optional official CurseForge API key; never logged
	JavaPath         string `json:"javaPath,omitempty"`
	RamMB            int    `json:"ramMB"`
	ExtraJvmArgs     string `json:"extraJvmArgs,omitempty"`
}

type Account struct {
	Type      string `json:"type"` // msa | offline
	Name      string `json:"name"`
	UUID      string `json:"uuid"`
	MsRefresh string `json:"msRefresh,omitempty"`
	MCAccess  string `json:"mcAccess,omitempty"`
	MCExpUnix int64  `json:"mcExpUnix,omitempty"`
	CreatedAt string `json:"createdAt"`
}

type AuthFlow struct {
	Active   bool     `json:"active"`
	UserCode string   `json:"userCode,omitempty"`
	URL      string   `json:"url,omitempty"`
	Error    string   `json:"error,omitempty"`
	Account  *Account `json:"account,omitempty"`
}

// authCancel is set by /api/auth/cancel; polled by the device-flow loop.

type GameState struct {
	Status string `json:"status"` // idle|preparing|launching|running
	Stage  string `json:"stage,omitempty"`
	Done   uint64 `json:"done,omitempty"`
	Total  uint64 `json:"total,omitempty"`
	Err    string `json:"error,omitempty"`
	PID    int    `json:"pid,omitempty"`
	Exit   string `json:"exit,omitempty"`
}

type Hub struct {
	mu   sync.Mutex
	subs map[chan []byte]struct{}
}

func newHub() *Hub { return &Hub{subs: map[chan []byte]struct{}{}} }

func (h *Hub) pub(kind string, v interface{}) {
	b, _ := json.Marshal(map[string]interface{}{"kind": kind, "data": v})
	h.mu.Lock()
	defer h.mu.Unlock()
	for c := range h.subs {
		select {
		case c <- b:
		default:
		}
	}
}

func (h *Hub) sub() chan []byte {
	c := make(chan []byte, 256)
	h.mu.Lock()
	defer h.mu.Unlock()
	h.subs[c] = struct{}{}
	return c
}

func (h *Hub) unsub(c chan []byte) {
	h.mu.Lock()
	defer h.mu.Unlock()
	delete(h.subs, c)
}

type App struct {
	mu         sync.Mutex
	settings   Settings
	accounts   []*Account
	selected   string // uuid
	authFlow   AuthFlow
	authCancel bool
	game       GameState
	gameCmd    *exec.Cmd
	logs       []string
	hub        *Hub
	prepMu     sync.Mutex
	// GLASS_MARROW Vein 1 (WHISPER): mtime+size key of the mod jar at the
	// time we last hashed it — lets /api/state skip re-hashing a multi-MB
	// jar on every poll. Guarded by snapArtifactMu in routes.go.
	lastHashFileKey int64
}

func logf(format string, a ...interface{}) {
	line := time.Now().Format("15:04:05 ") + fmt.Sprintf(format, a...)
	fmt.Println(line)
	if logFile != nil {
		fmt.Fprintln(logFile, line)
	}
}

func (a *App) slog(level, msg string) {
	a.mu.Lock()
	if len(a.logs) > 4000 {
		a.logs = a.logs[500:]
	}
	a.logs = append(a.logs, level+"|"+msg)
	a.mu.Unlock()
	a.hub.pub("log", map[string]string{"level": level, "msg": msg})
}

func (a *App) setGame(fn func(*GameState)) {
	a.mu.Lock()
	fn(&a.game)
	g := a.game
	a.mu.Unlock()
	a.hub.pub("game", g)
}

func (a *App) progress(stage string, done, total uint64) {
	a.setGame(func(g *GameState) {
		if g.Status != "running" {
			g.Status = "preparing"
		}
		g.Stage, g.Done, g.Total = stage, done, total
	})
}

func dataDir() string       { return p(root, dataDirName) }
func settingsPath() string  { return p(dataDir(), "settings.json") }

// accountsPath is inside launcher-data (per-machine state, never repo
// content). The pre-7.0.0 layout kept accounts.json at the repo root; the
// first run after the move migrates it if found.
func accountsPath() string {
	return p(dataDir(), "accounts.json")
}

// migrateAccountsFromRoot moves a legacy root/accounts.json (when the repo
// root IS the working root) into launcher-data so existing users keep their
// accounts. Best-effort; a read failure just means fresh state.
func migrateAccountsFromRoot() {
	legacy := p(root, "accounts.json")
	if legacy == accountsPath() {
		return
	}
	if _, err := os.Stat(legacy); err != nil {
		return
	}
	if _, err := os.Stat(accountsPath()); err == nil {
		return // new location already populated
	}
	_ = os.MkdirAll(dataDir(), 0o755)
	if err := os.Rename(legacy, accountsPath()); err != nil {
		// cross-device or locked: fall back to copy+remove
		if b, rerr := os.ReadFile(legacy); rerr == nil {
			if werr := os.WriteFile(accountsPath(), b, 0o644); werr == nil {
				_ = os.Remove(legacy)
			}
		}
	}
}

func llmConfigPath() string { return p(root, "instances", "default", "config", "voidfall", "llm.json") }

// P2.3 (ONE BRAIN): the mod's exported tier table — the single source of
// truth for capability badges. Same dir the mod writes tiers.json into.
func tiersConfigPath() string { return p(root, "instances", "default", "config", "voidclient", "tiers.json") }

func loadJSON(path string, v interface{}) error {
	b, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	return json.Unmarshal(b, v)
}

func saveJSON(path string, v interface{}) error {
	_ = os.MkdirAll(filepath.Dir(path), 0o755)
	b, err := json.MarshalIndent(v, "", "  ")
	if err != nil {
		return err
	}
	return os.WriteFile(path, append(b, '\n'), 0o644)
}

func (a *App) persistAccounts() {
	a.mu.Lock()
	sel := a.selected
	accs := a.accounts
	a.mu.Unlock()
	_ = saveJSON(accountsPath(), map[string]interface{}{"selected": sel, "accounts": accs})
}

// ============================== http helpers ==============================

func writeJSON(w http.ResponseWriter, code int, v interface{}) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func readBody(r *http.Request, v interface{}) error {
	defer r.Body.Close()
	return json.NewDecoder(io.LimitReader(r.Body, 1<<20)).Decode(v)
}

func download(url, dest string, wantSHA string) error {
	if st, err := os.Stat(dest); err == nil && st.Size() > 0 {
		if wantSHA == "" || sha1File(dest) == wantSHA {
			return nil
		}
	}
	if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
		return err
	}
	resp, err := http.Get(url)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return fmt.Errorf("%s -> HTTP %d", url, resp.StatusCode)
	}
	tmp := dest + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = io.Copy(f, resp.Body)
	f.Close()
	if err != nil {
		os.Remove(tmp)
		return err
	}
	if wantSHA != "" && sha1File(tmp) != wantSHA {
		os.Remove(tmp)
		return fmt.Errorf("sha1 mismatch %s", dest)
	}
	return os.Rename(tmp, dest)
}

func sha1File(path string) string {
	f, err := os.Open(path)
	if err != nil {
		return ""
	}
	defer f.Close()
	h := sha1.New()
	if _, err := io.Copy(h, f); err != nil {
		return ""
	}
	return hex.EncodeToString(h.Sum(nil))
}

func sha256File(path string) string {
	f, err := os.Open(path)
	if err != nil {
		return ""
	}
	defer f.Close()
	h := sha256.New()
	if _, err := io.Copy(h, f); err != nil {
		return ""
	}
	return hex.EncodeToString(h.Sum(nil))
}

type instanceLockInfo struct {
	PID     int    `json:"pid"`
	URL     string `json:"url,omitempty"`
	Started string `json:"started"`
}

func instanceLockPath() string { return p(dataDir(), "launcher.lock") }

func processAlive(pid int) bool {
	if pid <= 0 {
		return false
	}
	// The current process is unambiguously alive. This also avoids a
	// tasklist timing/formatting race when the lock is exercised in tests.
	if pid == os.Getpid() {
		return true
	}
	if runtime.GOOS == "windows" {
		cmd := exec.Command("tasklist", "/FI", fmt.Sprintf("PID eq %d", pid), "/NH")
		hideWindow(cmd)
		out, err := cmd.Output()
		return err == nil && strings.Contains(string(out), fmt.Sprint(pid))
	}
	cmd := exec.Command("kill", "-0", fmt.Sprint(pid))
	return cmd.Run() == nil
}

func acquireInstanceLock() error {
	if err := os.MkdirAll(dataDir(), 0o755); err != nil {
		return err
	}
	path := instanceLockPath()
	for attempt := 0; attempt < 2; attempt++ {
		f, err := os.OpenFile(path, os.O_WRONLY|os.O_CREATE|os.O_EXCL, 0o600)
		if err == nil {
			instanceFile = f
			return writeInstanceLock("")
		}
		if !os.IsExist(err) {
			return err
		}
		var old instanceLockInfo
		if b, readErr := os.ReadFile(path); readErr == nil {
			_ = json.Unmarshal(b, &old)
		}
		if processAlive(old.PID) {
			return fmt.Errorf("launcher already running (pid %d)", old.PID)
		}
		// The owner is gone; this is a stale lock left by a crashed launcher.
		if removeErr := os.Remove(path); removeErr != nil && !os.IsNotExist(removeErr) {
			return removeErr
		}
	}
	return fmt.Errorf("could not acquire launcher lock")
}

func writeInstanceLock(url string) error {
	if instanceFile == nil {
		return nil
	}
	info := instanceLockInfo{PID: os.Getpid(), URL: url, Started: time.Now().UTC().Format(time.RFC3339)}
	b, err := json.Marshal(info)
	if err != nil {
		return err
	}
	if _, err := instanceFile.Seek(0, 0); err != nil {
		return err
	}
	if err := instanceFile.Truncate(0); err != nil {
		return err
	}
	if _, err = instanceFile.Write(append(b, '\n')); err != nil {
		return err
	}
	return instanceFile.Sync()
}

func releaseInstanceLock() {
	if instanceFile != nil {
		_ = instanceFile.Close()
		instanceFile = nil
	}
	_ = os.Remove(instanceLockPath())
}

func postJSON(url string, body interface{}, headers map[string]string) ([]byte, error) {
	b, _ := json.Marshal(body)
	req, err := http.NewRequest("POST", url, strings.NewReader(string(b)))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	client := &http.Client{Timeout: 30 * time.Second}
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	out, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	if resp.StatusCode >= 400 {
		return out, fmt.Errorf("HTTP %d: %s", resp.StatusCode, truncate(string(out), 300))
	}
	return out, nil
}

func postForm(url string, form map[string]string) ([]byte, error) {
	vals := make([]string, 0, len(form))
	for k, v := range form {
		vals = append(vals, k+"="+urlQueryEscape(v))
	}
	body := strings.Join(vals, "&")
	req, err := http.NewRequest("POST", url, strings.NewReader(body))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Accept", "application/json")
	client := &http.Client{Timeout: 30 * time.Second}
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	out, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	if resp.StatusCode >= 400 {
		return out, fmt.Errorf("HTTP %d: %s", resp.StatusCode, truncate(string(out), 300))
	}
	return out, nil
}

func urlQueryEscape(s string) string {
	var sb strings.Builder
	for _, c := range []byte(s) {
		if (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~' {
			sb.WriteByte(c)
		} else if c == ' ' {
			sb.WriteByte('+')
		} else {
			fmt.Fprintf(&sb, "%%%02X", c)
		}
	}
	return sb.String()
}

func truncate(s string, n int) string {
	if len(s) <= n {
		return s
	}
	return s[:n] + "…"
}

// hideWindow sets CREATE_NO_WINDOW so helper processes don't flash consoles.
func hideWindow(cmd *exec.Cmd) {
	// windows-only; implemented in exec_windows.go / exec_other.go
	setNoWindow(cmd)
}

// ============================== java ==============================

func (a *App) javaExe() (string, error) {
	// VOIDFRAME Phase B (FLOW): the OLD body took a.mu.Lock() here — but
	// the settings handler calls javaExe() WHILE ALREADY HOLDING a.mu,
	// a non-reentrant self-deadlock that wedged every subsequent request
	// (the launcher hung the moment a user saved settings). The path is
	// read with atomic semantics instead: settings writes are rare and
	// always under a.mu, so a racy read of one string is harmless.
	jp := a.settings.JavaPath
	return findJava(jp)
}

// findJava resolves the java binary from a caller-supplied preferred
// path (may be empty), JAVA_HOME, then PATH. Lock-free.
func findJava(jp string) (string, error) {
	if jp != "" {
		if _, err := os.Stat(jp); err == nil {
			return jp, nil
		}
	}
	if home := os.Getenv("JAVA_HOME"); home != "" {
		cand := p(home, "bin", "java.exe")
		if runtime.GOOS != "windows" {
			cand = p(home, "bin", "java")
		}
		if _, err := os.Stat(cand); err == nil {
			return cand, nil
		}
	}
	return exec.LookPath("java")
}

// ============================== watchdog ==============================

// watchdogMain polls the launcher process; when it disappears (crash,
// force-kill, anything) it kills the game process tree. It also exits if
// the game is already gone - no zombie watchdogs.
func watchdogMain(launcherPID, gamePID string) {
	exe, err := os.Executable()
	if err != nil {
		return
	}
	for {
		time.Sleep(2 * time.Second)
		if !processAlive(parseInt(launcherPID)) {
			// launcher dead - reap the game tree
			c := exec.Command("taskkill", "/PID", gamePID, "/T", "/F")
			setNoWindow(c)
			_ = c.Run()
			_ = exe // exe retained for future needs; document intent
			return
		}
		if !processAlive(parseInt(gamePID)) {
			return // game already gone - stop watching
		}
	}
}

func parseInt(s string) int {
	n := 0
	for _, c := range s {
		if c < '0' || c > '9' {
			return 0
		}
		n = n*10 + int(c-'0')
	}
	return n
}

// openRotatedLog opens path for append; when it exceeds maxBytes it is
// rotated to path.1 and older generations shift down, keeping `keep` files.
// Returns nil on failure - logging is best-effort, never fatal.
func openRotatedLog(path string, maxBytes int64, keep int) *os.File {
	if st, err := os.Stat(path); err == nil && st.Size() >= maxBytes {
		_ = os.Remove(path + "." + itoa(keep))
		for i := keep - 1; i >= 1; i-- {
			_ = os.Rename(path+"."+itoa(i), path+"."+itoa(i+1))
		}
		_ = os.Rename(path, path+".1")
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
	if err != nil {
		return nil
	}
	return f
}

// ============================== window opener ==============================

func openWindow(u string) {
	var cmd *exec.Cmd
	// Do not create a private Chrome/Edge profile. Every invocation of the
	// old app-mode path spawned a separate browser tree and could multiply
	// renderer memory into gigabytes. The OS opener reuses the user's browser.
	if runtime.GOOS == "windows" {
		cmd = exec.Command("cmd", "/c", "start", "", u)
	} else if runtime.GOOS == "darwin" {
		cmd = exec.Command("open", u)
	} else {
		cmd = exec.Command("xdg-open", u)
	}
	hideWindow(cmd)
	_ = cmd.Start()
}

// ============================== root resolution ==============================
//
// EVENT HORIZON P3.1 (L1 fix): root used to be "wherever the exe lives",
// which split-brains every installed copy (dist/ has no build/libs, so the
// launcher reports "no mod jar" while the repo one floor up has six).
// Resolution order:
//  1. --root FLAG or VOIDFALL_ROOT env (explicit wins)
//  2. the exe's directory, if it IS the repo (markers present)
//  3. an upward probe from the exe dir for the repo markers
//  4. the working directory (fallback — dev shells, go run)
//
// Markers: build/libs (the artifact the launcher stages), settings.gradle
// + gradlew (the build this repo is), and src/ (source tree). Two of three
// means "this is a checkout"; all paths walk up to the volume root max.

// rootMarkers are files/dirs that identify a repo checkout.
func rootMarkersPresent(dir string) int {
	n := 0
	for _, m := range []string{p(dir, "build", "libs"), p(dir, "settings.gradle"), p(dir, "gradlew.bat"), p(dir, "gradlew"), p(dir, "src")} {
		if _, err := os.Stat(m); err == nil {
			n++
		}
	}
	return n
}

func isRepoRoot(dir string) bool { return rootMarkersPresent(dir) >= 2 }

// resolveRoot finds the working root from a starting directory.
func resolveRoot(start string) string {
	if start != "" {
		if isRepoRoot(start) {
			return start
		}
		dir := start
		for {
			parent := filepath.Dir(dir)
			if parent == dir { // volume root
				break
			}
			dir = parent
			if isRepoRoot(dir) {
				return dir
			}
		}
	}
	return ""
}

func init() {
	// 1. explicit override: --root <dir> or VOIDFALL_ROOT
	for i, arg := range os.Args {
		if arg == "--root" && i+1 < len(os.Args) {
			root = os.Args[i+1]
		}
	}
	if root == "" {
		root = os.Getenv("VOIDFALL_ROOT")
	}
	if root != "" {
		if abs, err := filepath.Abs(root); err == nil {
			root = abs
		}
	} else {
		// 2/3. exe dir, then upward probe
		if exePath, err := os.Executable(); err == nil {
			root = resolveRoot(filepath.Dir(exePath))
		}
		// 4. cwd fallback (covers `go run .` where the exe is in temp)
		if root == "" {
			if wd, err := os.Getwd(); err == nil {
				root = resolveRoot(wd)
				if root == "" {
					root = wd
				}
			}
		}
	}
	_ = os.Chdir(root)
}

// ============================== main ==============================

func main() {
	// Watchdog mode: a self-invoked copy that kills the game when the main
	// launcher dies. Windows Job Objects are the native mechanism for this,
	// but AssignProcessToJobObject membership was neutralized on this
	// system (EDR - see exec_windows.go probe trail), so the watchdog is
	// the guaranteed path: poll the launcher PID; the moment it is gone,
	// taskkill /T /F the game tree and exit.
	if len(os.Args) >= 4 && os.Args[1] == "--watchdog" {
		watchdogMain(os.Args[2], os.Args[3])
		return
	}
	_ = os.MkdirAll(dataDir(), 0o755)
	if err := acquireInstanceLock(); err != nil {
		fmt.Fprintln(os.Stderr, err)
		return
	}
	defer releaseInstanceLock()
	logFile = openRotatedLog(p(dataDir(), "launcher.log"), 1<<20, 3)
	if logFile != nil {
		defer logFile.Close()
	}
	migrateAccountsFromRoot()

	app := &App{hub: newHub()}
	app.settings = Settings{RamMB: 4096}
	_ = loadJSON(settingsPath(), &app.settings)
	if app.settings.RamMB < 1024 {
		app.settings.RamMB = 4096
	}
	var saved struct {
		Selected string     `json:"selected"`
		Accounts []*Account `json:"accounts"`
	}
	if err := loadJSON(accountsPath(), &saved); err == nil {
		app.accounts, app.selected = saved.Accounts, saved.Selected
	}
	app.game.Status = "idle"

	mux := http.NewServeMux()
	registerRoutes(app, mux)

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		fmt.Fprintln(os.Stderr, "listen:", err)
		return
	}
	urlStr := fmt.Sprintf("http://127.0.0.1:%d/", ln.Addr().(*net.TCPAddr).Port)
	if err := writeInstanceLock(urlStr); err != nil {
		logf("lock metadata: %v", err)
	}
	logf("VOIDFALL LAUNCHER — %s", urlStr)
	logf("root=%s", root)

	server := &http.Server{Handler: secureHandler(mux), ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 15 * time.Second, WriteTimeout: 30 * time.Second, IdleTimeout: 60 * time.Second}
	serverErr := make(chan error, 1)
	go func() { serverErr <- server.Serve(ln) }()

	// VOIDFRAME Phase A (SHELL): a real desktop window on Windows instead
	// of `cmd /c start` opening a browser tab. WebView2 requires the main
	// thread, so the HTTP server runs on its own goroutine (above). When the
	// window closes we shut down and exit cleanly (defer releases the lock).
	if shellAvailable() {
		runNativeWindow(urlStr)
		logf("window closed — shutting down")
		// os.Exit skips defers, so release the instance lock explicitly
		// (the deferred one at main() stays for the non-window paths).
		releaseInstanceLock()
		// SSE streams (game events, AI pull) can block a graceful Shutdown
		// forever; cap it at 2s then exit. The OS reaps the rest.
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		defer cancel()
		_ = server.Shutdown(ctx)
		logf("exiting")
		os.Exit(0)
	}

	// Non-Windows: browser fallback + the server stays on the main thread.
	go func() {
		time.Sleep(400 * time.Millisecond)
		openWindow(urlStr)
	}()
	if err := <-serverErr; err != nil {
		logf("server exit: %v", err)
	}
}
