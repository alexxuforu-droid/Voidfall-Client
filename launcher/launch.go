package main

import (
	"bufio"
	"fmt"
	"io"
	"net"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"time"
)

func base(path string) string { return filepath.Base(path) }

// normalizeServerAddr validates the value passed to Minecraft's quick-play
// argument. It intentionally accepts a hostname without a port because the
// game can apply its normal default, while rejecting URLs and malformed ports
// before the expensive version/asset preparation starts.
func normalizeServerAddr(raw string) (string, error) {
	addr := strings.TrimSpace(raw)
	if addr == "" {
		return "", nil
	}
	if len(addr) > 255 || strings.ContainsAny(addr, "\r\n\t /\\") {
		return "", fmt.Errorf("invalid server address")
	}
	if strings.Count(addr, ":") == 0 {
		return addr, nil
	}
	host, port, err := net.SplitHostPort(addr)
	if err != nil || host == "" || port == "" {
		return "", fmt.Errorf("server address must be host:port (IPv6 uses [host]:port)")
	}
	portNumber, err := strconv.Atoi(port)
	if err != nil || portNumber < 1 || portNumber > 65535 {
		return "", fmt.Errorf("server port must be between 1 and 65535")
	}
	return net.JoinHostPort(host, strconv.Itoa(portNumber)), nil
}

// launchGame runs the full pipeline then spawns KnotClient.
func (a *App) launchGame(serverAddr string, fullscreen bool) error {
	var err error
	if serverAddr, err = normalizeServerAddr(serverAddr); err != nil {
		return err
	}
	a.mu.Lock()
	if a.game.Status == "running" || a.game.Status == "launching" || a.game.Status == "preparing" {
		a.mu.Unlock()
		return fmt.Errorf("game already running")
	}
	a.mu.Unlock()

	if err := a.ensureVersion(); err != nil {
		return err
	}

	a.setGame(func(g *GameState) { g.Status, g.Stage, g.Err = "launching", "jvm", "" })

	vj, err := fetchVersionJSON()
	if err != nil {
		return err
	}
	account, mcToken, err := a.ensureFreshMC()
	if err != nil {
		return err
	}
	artifact := findModArtifact()
	modJar := artifact.Path
	if modJar == "" {
		return fmt.Errorf("no void-client jar in build/libs - run gradlew build first")
	}

	java, err := a.javaExe()
	if err != nil {
		return fmt.Errorf("java not found: %w (set it in Settings)", err)
	}
	// A configured-but-missing java path is a fault the user must fix, not a
	// silent PATH fallback — the PATH copy can be a different JDK entirely
	// (e.g. 25 vs the configured 21). Block with a plain, actionable error.
	a.mu.Lock()
	configured := a.settings.JavaPath
	a.mu.Unlock()
	if configured != "" {
		if _, statErr := os.Stat(configured); statErr != nil {
			return fmt.Errorf("configured java not found: %s - open Settings and pick a valid java.exe", configured)
		}
	}

	gameDir := p("instances", "default")
	for _, d := range []string{gameDir, p(gameDir, "mods"), p(gameDir, "config", "voidfall")} {
		if err := os.MkdirAll(d, 0o755); err != nil {
			return err
		}
	}

	// stage mods into instance (newest only)
	apiLocal := p("launcher", "libs", apiJarName)
	stale, _ := filepath.Glob(p(gameDir, "mods", "void-client-*.jar"))
	for _, s := range stale {
		if !strings.EqualFold(base(s), base(modJar)) {
			_ = os.Remove(s)
		}
	}
	for _, src := range []string{modJar, apiLocal} {
		if _, err := os.Stat(src); err != nil {
			continue
		}
		dst := p(gameDir, "mods", base(src))
		if err := stageArtifact(src, dst); err != nil {
			return fmt.Errorf("stage %s: %w", base(src), err)
		}
	}

	// classpath: client jar + every library + loader + mods.
	// VOIDFRAME Phase B: natives jars are EXCLUDED — LWJGL natives jars
	// carry the same classes as the core jar, and Knot's verifyClasspath
	// dies with "duplicate ASM classes found on classpath" when both are
	// present. Natives belong on java.library.path (extracted already via
	// extractNatives), never on the classpath. The vanilla launcher does
	// exactly this split.
	var libs []string
	_ = filepath.Walk("libraries", func(path string, info os.FileInfo, err error) error {
		if err == nil && strings.HasSuffix(path, ".jar") && !strings.Contains(path, "-natives-") {
			libs = append(libs, path)
		}
		return nil
	})
	cp := append([]string{p("versions", mcVersion, "client.jar")}, libs...)
	cp = append(cp,
		p("launcher", "libs", fmt.Sprintf("fabric-loader-%s.jar", loaderVer)),
		p(gameDir, "mods", base(modJar)),
	)
	if _, err := os.Stat(apiLocal); err == nil {
		cp = append(cp, p(gameDir, "mods", apiJarName))
	}
	sep := ":"
	if runtime.GOOS == "windows" {
		sep = ";"
	}

	a.mu.Lock()
	ram := a.settings.RamMB
	extra := strings.Fields(a.settings.ExtraJvmArgs)
	a.mu.Unlock()

	args := []string{
		fmt.Sprintf("-Xmx%dM", ram), "-Xms512M",
		"-Djava.library.path=" + p("versions", mcVersion, "natives"),
		"-Dfabric.loader.brand=Voidfall",
		fmt.Sprintf("-Dfabric.loader.version=%s", loaderVer),
	}
	args = append(args, extra...)
	args = append(args,
		"-cp", strings.Join(cp, sep),
		"net.fabricmc.loader.impl.launch.knot.KnotClient",
		"--username", account.Name,
		"--uuid", account.UUID,
		"--accessToken", mcToken,
		"--version", "Voidfall-" + modVersionFromJar(base(modJar)),
		"--gameDir", gameDir,
		"--assetsDir", "assets",
		"--assetIndex", vj.AssetIndex.ID,
		"--userType", "msa",
		"--versionType", "release",
	)
	if fullscreen {
		args = append(args, "--fullscreen")
	}
	if serverAddr != "" {
		args = append(args, "--quickPlayMultiplayer", serverAddr)
	}
	if runtime.GOOS == "darwin" {
		args = append([]string{"-XstartOnFirstThread"}, args...)
	}

	cmd := exec.Command(java, args...)
	cmd.Dir = root
	stdout, _ := cmd.StdoutPipe()
	stderr, _ := cmd.StderrPipe()
	hideWindow(cmd)

	a.slog("INFO", fmt.Sprintf("launch: %s @ %s (latest mod %s, build b%d)", account.Name, mcVersion, base(modJar), artifact.Build))
	if err := cmd.Start(); err != nil {
		return fmt.Errorf("start java: %w", err)
	}

	a.mu.Lock()
	a.gameCmd = cmd
	pid := cmd.Process.Pid
	a.mu.Unlock()
	// Windows: tie the JVM to a kill-on-close Job Object so it cannot
	// outlive the launcher (fault scenario 5: force-kill -> orphan game).
	// Belt-and-suspenders: the Job Object is the native guarantee, and a
	// self-watchdog covers systems where job membership is neutralized
	// (proven to happen under some EDR policies).
	if msg := attachGameJobCmd(cmd); msg != "" {
		a.slog("WARN", "job attach failed: "+msg)
	}
	if exe, err := os.Executable(); err == nil {
		wd := exec.Command(exe, "--watchdog", fmt.Sprint(os.Getpid()), fmt.Sprint(pid))
		hideWindow(wd)
		if err := wd.Start(); err == nil {
			go func() { _ = wd.Wait() }()
		}
	}
	a.setGame(func(g *GameState) { g.Status, g.Stage, g.PID, g.Exit = "running", "booting", pid, "" })
	go a.streamGameLogs(stdout, stderr)

	go func() {
		err := cmd.Wait()
		code := 0
		msg := ""
		if err != nil {
			code = 1
			if ee, ok := err.(*exec.ExitError); ok {
				code = ee.ExitCode()
			}
			msg = fmt.Sprintf("exit code %d", code)
		} else {
			msg = "clean exit"
		}
		a.mu.Lock()
		a.gameCmd = nil
		a.mu.Unlock()
		a.setGame(func(g *GameState) { g.Status, g.Stage, g.PID, g.Exit = "idle", "", 0, msg })
		a.slog("INFO", "game "+msg)
	}()
	return nil
}

func mustSize(path string) int64 {
	st, err := os.Stat(path)
	if err != nil {
		return -1
	}
	return st.Size()
}

// modVersionFromJar turns "void-client-4.6.0-b113.jar" into "4.6.0" so the
// crash-report version string always matches the jar actually staged.
func modVersionFromJar(jarBase string) string {
	s := strings.TrimSuffix(strings.TrimPrefix(jarBase, "void-client-"), ".jar")
	if i := strings.Index(s, "-b"); i > 0 {
		s = s[:i]
	}
	if s == "" {
		return "dev"
	}
	return s
}

// stageArtifact makes the content check authoritative and uses a temporary
// file so a failed copy can never leave a truncated jar in the instance.
func stageArtifact(src, dst string) error {
	srcHash := sha256File(src)
	if srcHash == "" {
		return fmt.Errorf("cannot hash source")
	}
	if existing, err := os.Stat(dst); err == nil && existing.Size() == mustSize(src) && sha256File(dst) == srcHash {
		return nil
	}
	if err := os.MkdirAll(filepath.Dir(dst), 0o755); err != nil {
		return err
	}
	tmp := dst + ".part"
	_ = os.Remove(tmp)
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	out, err := os.OpenFile(tmp, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o644)
	if err != nil {
		_ = in.Close()
		return err
	}
	_, copyErr := io.Copy(out, in)
	_ = in.Close()
	_ = out.Close()
	if copyErr != nil {
		_ = os.Remove(tmp)
		return copyErr
	}
	if sha256File(tmp) != srcHash {
		_ = os.Remove(tmp)
		return fmt.Errorf("sha256 mismatch after copy")
	}
	backup := dst + ".bak"
	_ = os.Remove(backup)
	if err := os.Rename(dst, backup); err != nil && !os.IsNotExist(err) {
		_ = os.Remove(tmp)
		return err
	}
	if err := os.Rename(tmp, dst); err != nil {
		if _, backupErr := os.Stat(backup); backupErr == nil {
			_ = os.Rename(backup, dst)
		}
		_ = os.Remove(tmp)
		return err
	}
	_ = os.Remove(backup)
	return nil
}

var bootMarkers = []string{
	"Backend library: LWJGL",
	"Sound engine started",
	"OpenAL initialized",
}

func (a *App) streamGameLogs(stdout, stderr io.Reader) {
	done := make(chan struct{}, 2)
	scan := func(r io.Reader) {
		if r == nil {
			done <- struct{}{}
			return
		}
		sc := bufio.NewScanner(r)
		sc.Buffer(make([]byte, 1<<16), 1<<20)
		for sc.Scan() {
			line := sc.Text()
			level := "GAME"
			low := strings.ToLower(line)
			switch {
			case strings.Contains(low, "error") || strings.Contains(low, "exception"):
				level = "ERROR"
			case strings.Contains(low, "warn"):
				level = "WARN"
			}
			a.slog(level, line)
			for _, m := range bootMarkers {
				if strings.Contains(line, m) {
					a.setGame(func(g *GameState) {
						if g.Stage == "booting" {
							g.Stage = "in game"
						}
					})
				}
			}
		}
		done <- struct{}{}
	}
	go scan(stdout)
	go scan(stderr)
	<-done
	<-done
}

func (a *App) stopGame() error {
	a.mu.Lock()
	cmd := a.gameCmd
	a.mu.Unlock()
	if cmd == nil || cmd.Process == nil {
		return fmt.Errorf("game not running")
	}
	if runtime.GOOS == "windows" {
		c := exec.Command("taskkill", "/PID", fmt.Sprint(cmd.Process.Pid), "/T", "/F")
		hideWindow(c)
		_ = c.Run()
	} else {
		_ = cmd.Process.Kill()
	}
	time.Sleep(200 * time.Millisecond)
	return nil
}
