package main

import (
	"os/exec"
	"sync"
	"testing"
)

// TestOllamaProcSnapshotRace verifies that concurrent snapshot/set/clear
// calls on the ollamaProc struct are race-free under -race. The struct was
// introduced to replace a shared Mutex around runningOllamaCmd /
// runningOllamaPath globals that suffered a write/read race under
// concurrent GPU-mode changes (UI handler + SSE event).
func TestOllamaProcSnapshotRace(t *testing.T) {
	p := &ollamaProc{}
	var wg sync.WaitGroup
	for i := 0; i < 50; i++ {
		wg.Add(3)
		go func() {
			defer wg.Done()
			p.snapshot()
		}()
		go func() {
			defer wg.Done()
			p.set(&exec.Cmd{}, "/tmp/ollama")
		}()
		go func() {
			defer wg.Done()
			p.clear()
		}()
	}
	wg.Wait()
	_, path := p.snapshot()
	if path != "" && path != "/tmp/ollama" {
		t.Fatalf("unexpected path: %q", path)
	}
}

// TestOllamaProcSnapshotEmpty pins the "no process tracked" behavior so
// restartOllama's "Ollama was not started by the launcher" branch keeps
// working after the refactor.
func TestOllamaProcSnapshotEmpty(t *testing.T) {
	p := &ollamaProc{}
	cmd, path := p.snapshot()
	if cmd != nil {
		t.Fatalf("expected nil cmd on empty proc, got %#v", cmd)
	}
	if path != "" {
		t.Fatalf("expected empty path on empty proc, got %q", path)
	}
}