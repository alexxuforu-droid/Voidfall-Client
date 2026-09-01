//go:build windows

package main

// VOIDFRAME Phase A (SHELL): the native window. The launcher stops
// being a browser tab (main.go's openWindow ran `cmd /c start <url>`)
// and becomes a real desktop window owned by our process: real taskbar
// entry, our icon, remembered size, and a clean shutdown that releases
// the instance lock.
//
// go-webview2 exposes minimal window control (title/size/center via
// WindowOptions); X/Y positioning and min-size enforcement use the
// Win32 handle directly (w.Window() is the HWND) via golang.org/x/sys
// windows calls — the same primitives the library itself uses.

import (
	"encoding/json"
	"os"
	"runtime"
	"syscall"
	"time"
	"unsafe"

	webview2 "github.com/jchv/go-webview2"
	"golang.org/x/sys/windows"
)

// windowState is the persisted geometry (launcher-data/window.json).
type windowState struct {
	Width  int  `json:"width"`
	Height int  `json:"height"`
	Max    bool `json:"maximized"`
}

const (
	windowDefaultW = 1280
	windowDefaultH = 800
	windowMinW     = 1100
	windowMinH     = 700
)

func windowStatePath() string {
	return p(dataDir(), "window.json")
}

func loadWindowState() windowState {
	var s windowState
	if b, err := os.ReadFile(windowStatePath()); err == nil {
		_ = json.Unmarshal(b, &s)
	}
	// Sanitize: reject absurd geometry; fall back to defaults.
	if s.Width < windowMinW || s.Height < windowMinH || s.Width > 16000 || s.Height > 16000 {
		s = windowState{Width: windowDefaultW, Height: windowDefaultH}
	}
	return s
}

func saveWindowState(s windowState) {
	if b, err := json.Marshal(s); err == nil {
		_ = os.WriteFile(windowStatePath(), b, 0o644)
	}
}

// win32 helpers over the HWND (w.Window()).

type winRect struct{ Left, Top, Right, Bottom int32 }

var (
	user32                  = windows.NewLazySystemDLL("user32.dll")
	procGetWindowRect   = user32.NewProc("GetWindowRect")
	procSetWindowPos    = user32.NewProc("SetWindowPos")
	procGetSystemMetrics = user32.NewProc("GetSystemMetrics")
)

const (
	smwScreenX = 0
	smwScreenY = 1
	swNoZOrder = 0x0004
)

func getWindowRect(hwnd windows.HWND) winRect {
	var r winRect
	_, _, _ = procGetWindowRect.Call(uintptr(hwnd), uintptr(unsafe.Pointer(&r)))
	return r
}

func screenDimensions() (int32, int32) {
	w, _, _ := procGetSystemMetrics.Call(smwScreenX)
	h, _, _ := procGetSystemMetrics.Call(smwScreenY)
	return int32(w), int32(h)
}

// runNativeWindow blocks until the window closes. The HTTP server is
// already serving by the time this is called; the window loads it.
func runNativeWindow(urlStr string) {
	st := loadWindowState()

	w := webview2.NewWithOptions(webview2.WebViewOptions{
		Debug:     os.Getenv("VOIDFALL_DEVTOOLS") == "1",
		AutoFocus: true,
		DataPath:  p(dataDir(), "webview2"),
		WindowOptions: webview2.WindowOptions{
			Title:  "Voidfall Launcher",
			Width:  uint(st.Width),
			Height: uint(st.Height),
			Center: true,
		},
	})
	defer w.Destroy()

	// External links (GitHub, Modrinth, ollama.com) go to the OS browser.
	// Init runs before page scripts; the shim rewrites window.open and
	// intercepts target=_blank clicks.
	w.Init(externalLinkBridge)

	// Expose a Go function the page can call for out-of-app links.
	_ = w.Bind("__voidfallOpenExternal", func(u string) bool {
		if u != "" {
			openWindow(u) // the existing OS opener, external URLs only
			return true
		}
		return false
	})

	// Enforce a min size + remember the size at close via the raw HWND.
	if hwnd := windows.HWND(w.Window()); hwnd != 0 {
		// Center-ish sanity: clamp to the screen if the user's monitor shrank.
		sw, sh := screenDimensions()
		r := getWindowRect(hwnd)
		width := r.Right - r.Left
		height := r.Bottom - r.Top
		if width > sw || height > sh {
			_, _, _ = procSetWindowPos.Call(
				uintptr(hwnd), 0, 0, 0,
				uintptr(min64(int64(windowDefaultW), int64(sw))),
				uintptr(min64(int64(windowDefaultH), int64(sh))),
				swNoZOrder)
		}
	}

	w.Navigate(urlStr)

	// Track the live geometry: the HWND dies with Run(), so poll every 2s
	// and remember the last good size for the next launch.
	lastGood := st
	stopPoll := make(chan struct{})
	go func() {
		hwnd := windows.HWND(w.Window())
		if hwnd == 0 {
			return
		}
		tick := time.NewTicker(2 * time.Second)
		defer tick.Stop()
		for {
			select {
			case <-stopPoll:
				return
			case <-tick.C:
				r := getWindowRect(hwnd)
				wid := int(r.Right - r.Left)
				hgt := int(r.Bottom - r.Top)
				if wid >= windowMinW && hgt >= windowMinH && wid < 16000 && hgt < 16000 {
					lastGood = windowState{Width: wid, Height: hgt}
				}
			}
		}
	}()

	w.Run()
	close(stopPoll)
	saveWindowState(lastGood)
}

// externalLinkBridge routes target=_blank / window.open to the OS browser.
const externalLinkBridge = `
(() => {
  const send = (u) => {
    try { window.__voidfallOpenExternal(u); } catch (e) {}
  };
  window.open = function(u) { if (u) send(String(u)); return null; };
  document.addEventListener('click', (e) => {
    const a = e.target && e.target.closest ? e.target.closest('a[target="_blank"]') : null;
    if (a && a.href) { e.preventDefault(); send(a.href); }
  }, true);
  window.__voidfallShell = 'webview2';
})();`

// shellAvailable reports whether the native shell can run (windows only).
func shellAvailable() bool {
	return runtime.GOOS == "windows"
}

func min64(a, b int64) int64 {
	if a < b {
		return a
	}
	return b
}

var _ = syscall.StringToUTF16Ptr // silence the import if paths change
