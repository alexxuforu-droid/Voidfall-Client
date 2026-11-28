package main

import (
	"os"
	"path/filepath"
	"testing"
)

// TestResolveRootProbesUpward pins EVENT HORIZON P3.1: an installed exe in
// <repo>/dist/ (or any nested dir) must resolve the repo root above it, not
// the exe's own directory (the old split-brain: "no jar in build/libs" while
// the jar sits one floor up).
func TestResolveRootProbesUpward(t *testing.T) {
	repo := t.TempDir()
	for _, m := range []string{filepath.Join("build", "libs"), "settings.gradle", "gradlew.bat"} {
		if err := os.MkdirAll(filepath.Join(repo, filepath.Dir(m)), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(filepath.Join(repo, m), []byte("x"), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	nested := filepath.Join(repo, "dist", "sub")
	if err := os.MkdirAll(nested, 0o755); err != nil {
		t.Fatal(err)
	}
	if got := resolveRoot(nested); got != repo {
		t.Fatalf("resolveRoot(nested) = %q, want %q", got, repo)
	}
	if got := resolveRoot(repo); got != repo {
		t.Fatalf("resolveRoot(repo) = %q, want %q", got, repo)
	}
}

// TestResolveRootEmptyOutsideRepo: a temp dir with no markers must not
// resolve upward to some unrelated parent (returns "" so the caller falls
// back to cwd).
func TestResolveRootEmptyOutsideRepo(t *testing.T) {
	dir := t.TempDir()
	if got := resolveRoot(dir); got != "" {
		t.Fatalf("resolveRoot(non-repo) = %q, want \"\"", got)
	}
}

// TestIsRepoRootNeedsTwoMarkers pins the marker threshold.
func TestIsRepoRootNeedsTwoMarkers(t *testing.T) {
	empty := t.TempDir()
	if isRepoRoot(empty) {
		t.Fatal("empty dir must not be a repo root")
	}
	dir := t.TempDir()
	for _, m := range []string{"settings.gradle", "gradlew"} {
		if err := os.WriteFile(filepath.Join(dir, m), []byte("x"), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	if !isRepoRoot(dir) {
		t.Fatal("two markers should qualify as a repo root")
	}
}
