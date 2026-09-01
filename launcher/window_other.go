//go:build !windows

package main

// VOIDFRAME Phase A (SHELL): the non-Windows fallback. A native window
// per-platform is its own future plan; macOS/Linux keep the browser
// fallback (documented in VOIDFRAME_PLAN.md) so CI stays green.

// runNativeWindow is never called on non-Windows (main checks
// shellAvailable), but the symbol must exist for the build.
func runNativeWindow(urlStr string) {
	openWindow(urlStr)
}

// shellAvailable reports whether the native shell can run.
func shellAvailable() bool {
	return false
}
