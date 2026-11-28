package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func timeSleepMs(ms int) { time.Sleep(time.Duration(ms) * time.Millisecond) }

// TestModBuildRejectsDoubleStart pins the P3.2 contract: the build route
// refuses a second concurrent build instead of stacking two gradlew runs.
func TestModBuildRejectsDoubleStart(t *testing.T) {
	// Point root at a temp dir with a fake wrapper so gradlewPath() succeeds.
	prev := root
	root = t.TempDir()
	t.Cleanup(func() { root = prev })
	wrapper := "gradlew.bat"
	if os.PathSeparator != '\\' {
		wrapper = "gradlew"
	}
	if err := os.WriteFile(filepath.Join(root, wrapper), []byte("#!/bin/sh\nexit 0\n"), 0o755); err != nil {
		t.Fatal(err)
	}

	buildMu.Lock()
	buildRunning = true // simulate an in-flight build
	buildMu.Unlock()
	t.Cleanup(func() {
		buildMu.Lock()
		buildRunning = false
		buildMu.Unlock()
	})

	rec := httptest.NewRecorder()
	modBuildHandler(nil, rec, httptest.NewRequest(http.MethodPost, "/api/mod/build", nil))
	if rec.Code != http.StatusConflict {
		t.Fatalf("double-start code = %d, want 409", rec.Code)
	}
	var body map[string]string
	if err := json.Unmarshal(rec.Body.Bytes(), &body); err != nil {
		t.Fatal(err)
	}
	if body["error"] == "" {
		t.Fatal("409 body should carry the reason")
	}
}

// TestModBuildRejectsNonRepoRoot: without a gradlew wrapper at root the
// endpoint must 409 (not pretend to build).
func TestModBuildRejectsNonRepoRoot(t *testing.T) {
	prev := root
	root = t.TempDir() // no wrapper inside
	t.Cleanup(func() { root = prev })

	rec := httptest.NewRecorder()
	modBuildHandler(nil, rec, httptest.NewRequest(http.MethodPost, "/api/mod/build", nil))
	if rec.Code != http.StatusConflict {
		t.Fatalf("no-wrapper code = %d, want 409", rec.Code)
	}
}

// TestModBuildMethodGuard: GET is rejected.
func TestModBuildMethodGuard(t *testing.T) {
	rec := httptest.NewRecorder()
	modBuildHandler(nil, rec, httptest.NewRequest(http.MethodGet, "/api/mod/build", nil))
	if rec.Code != http.StatusMethodNotAllowed {
		t.Fatalf("GET code = %d, want 405", rec.Code)
	}
}

// TestModBuildRunsAndClearsFlag: an end-to-end spawn against a fake
// wrapper that exits 0 — asserts the running flag clears and a success
// slog lands. Uses a real App so slog works.
func TestModBuildRunsAndClearsFlag(t *testing.T) {
	root = t.TempDir()
	t.Cleanup(func() { root = t.TempDir() }) // keep later tests unaffected
	wrapper := "gradlew.bat"
	if os.PathSeparator != '\\' {
		wrapper = "gradlew"
	}
	if err := os.WriteFile(filepath.Join(root, wrapper), []byte("#!/bin/sh\nexit 0\n"), 0o755); err != nil {
		t.Fatal(err)
	}

	a := &App{hub: newHub()}
	rec := httptest.NewRecorder()
	modBuildHandler(a, rec, httptest.NewRequest(http.MethodPost, "/api/mod/build", nil))
	if rec.Code != http.StatusOK {
		t.Fatalf("code = %d, want 200", rec.Code)
	}

	// The build runs on its own goroutine; poll until the flag clears
	// (fake wrapper exits immediately). A real wall-clock deadline, not a
	// fixed 50x10ms budget: spawning cmd.exe for the wrapper alone can
	// exceed half a second on a loaded machine, and this test flaked red
	// on CI-shaped load before.
	deadline := time.Now().Add(15 * time.Second)
	for time.Now().Before(deadline) {
		buildMu.Lock()
		done := !buildRunning
		buildMu.Unlock()
		if done {
			break
		}
		timeSleepMs(10)
	}
	buildMu.Lock()
	still := buildRunning
	buildMu.Unlock()
	if still {
		t.Fatal("buildRunning flag did not clear after wrapper exit")
	}
}
