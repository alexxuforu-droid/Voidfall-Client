package main

import (
	"os"
	"path/filepath"
	"sync"
	"testing"
	"time"
)

// GLASS_MARROW Vein 1 (WHISPER): /api/state must not re-hash the mod jar
// on every poll. cachedModHash keeps the last SHA-256 and invalidates it
// only when the jar's mtime+size key changes (or the 500ms window lapses
// with a different artifact). These tests exercise the invalidation
// logic against a real temp file.
func TestCachedModHashReusesWithinWindow(t *testing.T) {
	dir := t.TempDir()
	jar := filepath.Join(dir, "voidclient.jar")
	if err := os.WriteFile(jar, []byte("pretend mod jar bytes v1"), 0o644); err != nil {
		t.Fatal(err)
	}
	a := &App{}

	art := modArtifact{Path: jar, Build: 1}
	h1 := a.cachedModHash(art)
	if h1 == "" {
		t.Fatal("expected a hash for an existing jar")
	}
	// Poll again immediately — same file, inside the 500ms window.
	h2 := a.cachedModHash(art)
	if h1 != h2 {
		t.Fatalf("hash must be cached within the window: %q vs %q", h1, h2)
	}
}

func TestCachedModHashInvalidatesOnChange(t *testing.T) {
	dir := t.TempDir()
	jar := filepath.Join(dir, "voidclient.jar")
	if err := os.WriteFile(jar, []byte("pretend mod jar bytes v1"), 0o644); err != nil {
		t.Fatal(err)
	}
	a := &App{}

	h1 := a.cachedModHash(modArtifact{Path: jar, Build: 1})
	if h1 == "" {
		t.Fatal("expected initial hash")
	}

	// Replace the jar with different content + distinct mtime, and force
	// the 500ms window to lapse so the stat-based check runs.
	if err := os.WriteFile(jar, []byte("pretend mod jar bytes v2 -- replaced"), 0o644); err != nil {
		t.Fatal(err)
	}
	future := time.Now().Add(-600 * time.Millisecond)
	if err := os.Chtimes(jar, future, future); err != nil {
		t.Fatal(err)
	}
	// Force the window open by rewinding the cache stamp.
	snapArtifactMu.Lock()
	snapArtifactAt = time.Now().Add(-600 * time.Millisecond)
	snapArtifactMu.Unlock()

	h2 := a.cachedModHash(modArtifact{Path: jar, Build: 1})
	if h1 == h2 {
		t.Fatalf("hash must change when the jar changes: %q == %q", h1, h2)
	}
}

func TestCachedModHashEmptyPath(t *testing.T) {
	a := &App{}
	if got := a.cachedModHash(modArtifact{}); got != "" {
		t.Fatalf("empty artifact path must short-circuit to empty hash, got %q", got)
	}
}

// Concurrent polls must be safe: the UI polls every 4s but SSE handlers
// and manual refreshes can overlap.
func TestCachedModHashConcurrentPolls(t *testing.T) {
	dir := t.TempDir()
	jar := filepath.Join(dir, "voidclient.jar")
	if err := os.WriteFile(jar, []byte("shared jar"), 0o644); err != nil {
		t.Fatal(err)
	}
	a := &App{}
	art := modArtifact{Path: jar, Build: 1}

	var wg sync.WaitGroup
	results := make([]string, 16)
	for i := 0; i < 16; i++ {
		wg.Add(1)
		go func(i int) {
			defer wg.Done()
			results[i] = a.cachedModHash(art)
		}(i)
	}
	wg.Wait()
	for i, r := range results {
		if r == "" {
			t.Fatalf("poll %d returned empty hash", i)
		}
		if r != results[0] {
			t.Fatalf("poll %d returned %q, want %q (races must not produce divergent hashes)", i, r, results[0])
		}
	}
}