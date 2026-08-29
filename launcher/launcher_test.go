package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestStageArtifactReplacesSameSizeStaleContent(t *testing.T) {
	dir := t.TempDir()
	src := filepath.Join(dir, "source.jar")
	dst := filepath.Join(dir, "instance", "mods", "void-client.jar")
	if err := os.WriteFile(src, []byte("new-content"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := os.MkdirAll(filepath.Dir(dst), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(dst, []byte("old-content"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := stageArtifact(src, dst); err != nil {
		t.Fatal(err)
	}
	got, err := os.ReadFile(dst)
	if err != nil {
		t.Fatal(err)
	}
	if string(got) != "new-content" {
		t.Fatalf("staged content = %q", got)
	}
	if strings.TrimSpace(sha256File(dst)) == "" {
		t.Fatal("staged artifact has no sha256")
	}
}

func TestStageArtifactIsIdempotentForVerifiedContent(t *testing.T) {
	dir := t.TempDir()
	src := filepath.Join(dir, "source.jar")
	dst := filepath.Join(dir, "instance", "mods", "void-client.jar")
	if err := os.WriteFile(src, []byte("stable-content"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := stageArtifact(src, dst); err != nil {
		t.Fatal(err)
	}
	before, err := os.Stat(dst)
	if err != nil {
		t.Fatal(err)
	}
	if err := stageArtifact(src, dst); err != nil {
		t.Fatal(err)
	}
	after, err := os.Stat(dst)
	if err != nil {
		t.Fatal(err)
	}
	if !before.ModTime().Equal(after.ModTime()) {
		t.Fatal("verified artifact was copied again")
	}
}

func TestLauncherLockRejectsSecondInstance(t *testing.T) {
	previousRoot, previousFile := root, instanceFile
	root, instanceFile = t.TempDir(), nil
	t.Cleanup(func() {
		releaseInstanceLock()
		root, instanceFile = previousRoot, previousFile
	})
	if err := acquireInstanceLock(); err != nil {
		t.Fatal(err)
	}
	if err := acquireInstanceLock(); err == nil || !strings.Contains(err.Error(), "already running") {
		t.Fatalf("second lock attempt error = %v", err)
	}
}
