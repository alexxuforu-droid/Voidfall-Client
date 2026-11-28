package main

// POST /api/mod/build — EVENT HORIZON P3.2. The UI's fix-chip recovery
// button POSTs this endpoint when the mod jar is missing ("no jar in
// build/libs"). It was referenced from app.js since Phase D but never
// registered — a 404 on a button labeled "Build the mod". This spawns
// `gradlew build` at the working root, streams its output through slog
// (so the Logs view and SSE subscribers see progress live), and refuses
// to double-start while a build is already running.

import (
	"bufio"
	"fmt"
	"net/http"
	"os"
	"os/exec"
	"runtime"
	"strings"
	"sync"
)

var (
	buildMu      sync.Mutex
	buildRunning bool
)

// gradlewPath returns the wrapper for this OS, verified to exist at the
// working root. Empty string when there is no wrapper (not a repo checkout).
func gradlewPath() string {
	name := "gradlew.bat"
	if runtime.GOOS != "windows" {
		name = "./gradlew"
	}
	p := p(root, name)
	if _, err := os.Stat(p); err != nil {
		return ""
	}
	return p
}

func modBuildHandler(a *App, w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSON(w, 405, map[string]string{"error": "POST only"})
		return
	}
	gw := gradlewPath()
	if gw == "" {
		writeJSON(w, 409, map[string]string{"error": "no gradlew wrapper at the working root — not a dev checkout"})
		return
	}

	buildMu.Lock()
	if buildRunning {
		buildMu.Unlock()
		writeJSON(w, 409, map[string]string{"error": "a build is already running"})
		return
	}
	buildRunning = true
	buildMu.Unlock()

	writeJSON(w, 200, map[string]string{"status": "building"})
	a.slog("INFO", "mod build: gradlew build started (streaming to Logs)")

	go func() {
		defer func() {
			buildMu.Lock()
			buildRunning = false
			buildMu.Unlock()
		}()

		cmd := exec.Command(gw, "build", "-x", "test")
		cmd.Dir = root
		hideWindow(cmd)
		stdout, _ := cmd.StdoutPipe()
		stderr, _ := cmd.StderrPipe()
		if err := cmd.Start(); err != nil {
			a.slog("ERROR", "mod build: could not start gradlew: "+err.Error())
			return
		}
		scan := func(rr interface{ Read([]byte) (int, error) }, tag string) {
			sc := bufio.NewScanner(rr)
			sc.Buffer(make([]byte, 1<<16), 1<<20)
			for sc.Scan() {
				line := strings.TrimRight(sc.Text(), " \t\r")
				if line == "" {
					continue
				}
				level := "BUILD"
				up := strings.ToUpper(line)
				switch {
				case strings.Contains(up, "ERROR") || strings.Contains(up, "FAILED"):
					level = "ERROR"
				case strings.Contains(up, "WARN"):
					level = "WARN"
				}
				a.slog(level, tag+" "+line)
			}
		}
		done := make(chan struct{}, 2)
		go func() { scan(stdout, "[build]"); done <- struct{}{} }()
		go func() { scan(stderr, "[build]"); done <- struct{}{} }()
		<-done
		<-done

		err := cmd.Wait()
		if err != nil {
			a.slog("ERROR", "mod build FAILED: "+err.Error()+" — see Logs for the compiler output")
			return
		}
		art := findModArtifact()
		if art.Path == "" {
			a.slog("WARN", "mod build exited 0 but no jar found in build/libs — check build config")
			return
		}
		a.slog("INFO", fmt.Sprintf("mod build OK: %s (build b%d) — the fix-chip should clear on next state poll", base(art.Path), art.Build))
	}()
}
