//go:build !windows

package main

import "os/exec"

func setNoWindow(cmd *exec.Cmd) {}

// attachGameJobCmd is a Windows-only concern (Job Objects). Elsewhere the
// game dies with the launcher via process-group signaling.
func attachGameJobCmd(cmd *exec.Cmd) string { return "" }
