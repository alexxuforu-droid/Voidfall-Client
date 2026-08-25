// VOIDFALL LAUNCHER — Approach D (longtermgoal.md)
// Native, dependency-free (Go stdlib only): manifest fetch -> libraries ->
// assets -> authlib auth (or offline) -> KnotClient launch with Voidfall brand.
// Instance isolation under instances/{name}/. LLM toggle writes config/voidfall/llm.json.
//
// Build:  cd launcher && go build -o voidfall-launcher.exe .
package main

import (
	"bufio"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"time"
)

// ==== VOIDFALL palette (THE BLACK LOCK — true black, cyan only) ====
const (
	ansiBg    = "\033[40;0;0;0m"
	ansiReset = "\033[0m"
	ansiCyan  = "\033[38;2;0;212;170m"
	ansiDim   = "\033[38;2;154;154;162m"
	ansiText  = "\033[38;2;242;242;242m"
	ansiRed   = "\033[38;2;255;59;92m"
	ansiOK    = "\033[38;2;0;230;118m"
)

const (
	mcVersion    = "1.21.1"
	loaderJar    = "launcher/libs/fabric-loader-0.16.5.jar"
	apiJar       = "launcher/libs/fabric-api-0.105.0+1.21.1.jar"
	modJar       = "build/libs/void-client-4.0.0.jar"
	manifestURL  = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
	instanceName = "default"
)

var logFile *os.File

func logf(format string, a ...interface{}) {
	line := fmt.Sprintf(format, a...)
	fmt.Println(line)
	if logFile != nil {
		fmt.Fprintf(logFile, "%s\n", strings.ReplaceAll(line, "\033", ""))
	}
}

// ==== mojang manifest types ====
type manifest struct {
	Versions []struct {
		ID   string `json:"id"`
		Type string `json:"type"`
		URL  string `json:"url"`
	} `json:"versions"`
}

type versionJSON struct {
	Downloads struct {
		Client struct {
			URL  string `json:"url"`
			SHA1 string `json:"sha1"`
			Size int64  `json:"size"`
		} `json:"client"`
	} `json:"downloads"`
	Libraries []struct {
		Name string `json:"name"`
		URL  string `json:"url"`
		Downloads struct {
			Artifact struct {
				Path string `json:"path"`
				URL  string `json:"url"`
			} `json:"artifact"`
		} `json:"downloads"`
		Rules []struct {
			Action string `json:"action"`
			OS     struct {
				Name string `json:"name"`
			} `json:"os"`
		} `json:"rules"`
	} `json:"libraries"`
	AssetIndex struct {
		ID   string `json:"id"`
		URL  string `json:"url"`
	} `json:"assetIndex"`
}

type assetIndex struct {
	Objects map[string]struct {
		Hash string `json:"hash"`
	} `json:"objects"`
}

func httpGet(url string) ([]byte, error) {
	resp, err := http.Get(url)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	return io.ReadAll(resp.Body)
}

func download(url, dest string) error {
	if st, err := os.Stat(dest); err == nil && st.Size() > 0 {
		return nil // incremental: skip existing (SHA1 check elided for scaffold)
	}
	if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
		return err
	}
	resp, err := http.Get(url)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	tmp := dest + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = io.Copy(f, resp.Body)
	f.Close()
	if err != nil {
		return err
	}
	return os.Rename(tmp, dest)
}

func osName() string {
	switch runtime.GOOS {
	case "windows":
		return "windows"
	case "darwin":
		return "osx"
	default:
		return "linux"
	}
}

func ruleAllows(rules []struct {
	Action string `json:"action"`
	OS     struct {
		Name string `json:"name"`
	} `json:"os"`
}) bool {
	allow := len(rules) == 0
	for _, r := range rules {
		if r.OS.Name == "" || r.OS.Name == osName() {
			if r.Action == "allow" {
				allow = true
			} else if r.Action == "disallow" {
				allow = false
			}
		}
	}
	return allow
}

// ==== pipeline ====

func fetchVersion() (*versionJSON, string, error) {
	logf("%s[1/5]%s manifest...", ansiCyan, ansiDim)
	raw, err := httpGet(manifestURL)
	if err != nil {
		return nil, "", err
	}
	var m manifest
	if err := json.Unmarshal(raw, &m); err != nil {
		return nil, "", err
	}
	for _, v := range m.Versions {
		if v.ID == mcVersion {
			vraw, err := httpGet(v.URL)
			if err != nil {
				return nil, "", err
			}
			var vj versionJSON
			if err := json.Unmarshal(vraw, &vj); err != nil {
				return nil, "", err
			}
			return &vj, v.URL, nil
		}
	}
	return nil, "", fmt.Errorf("version %s not in manifest", mcVersion)
}

func downloadLibraries(vj *versionJSON) error {
	logf("%s[2/5]%s libraries...", ansiCyan, ansiDim)
	var wg sync.WaitGroup
	sem := make(chan struct{}, 8)
	fail := make(chan error, 1)
	for _, lib := range vj.Libraries {
		if !ruleAllows(lib.Rules) {
			continue
		}
		url := lib.URL
		if url == "" {
			continue
		}
		path := lib.Downloads.Artifact.Path
		if path == "" {
			// coordinate fallback: group:artifact:ver -> group/artifact/ver/artifact-ver.jar
			parts := strings.Split(lib.Name, ":")
			if len(parts) != 3 {
				continue
			}
			path = strings.ReplaceAll(parts[0], ".", "/") + "/" + parts[1] + "/" + parts[2] +
				"/" + parts[1] + "-" + parts[2] + ".jar"
		}
		dest := filepath.Join("libraries", filepath.FromSlash(path))
		wg.Add(1)
		go func(u, d string) {
			defer wg.Done()
			sem <- struct{}{}
			defer func() { <-sem }()
			if err := download(u, d); err != nil {
				select {
				case fail <- err:
				default:
				}
			}
		}(url, dest)
	}
	wg.Wait()
	select {
	case e := <-fail:
		return e
	default:
		return nil
	}
}

func downloadAssets(vj *versionJSON) error {
	logf("%s[3/5]%s assets (%s)...", ansiCyan, ansiDim, vj.AssetIndex.ID)
	iraw, err := httpGet(vj.AssetIndex.URL)
	if err != nil {
		return err
	}
	var ai assetIndex
	if err := json.Unmarshal(iraw, &ai); err != nil {
		return err
	}
	var wg sync.WaitGroup
	sem := make(chan struct{}, 16)
	for _, obj := range ai.Objects {
		h := obj.Hash
		dest := filepath.Join("assets", "objects", h[:2], h)
		if _, err := os.Stat(dest); err == nil {
			continue
		}
		wg.Add(1)
		go func(hash string) {
			defer wg.Done()
			sem <- struct{}{}
			defer func() { <-sem }()
			u := fmt.Sprintf("https://resources.download.minecraft.net/%s/%s", hash[:2], hash)
			_ = download(u, filepath.Join("assets", "objects", hash[:2], hash))
		}(h)
	}
	wg.Wait()
	return nil
}

func downloadClient(vj *versionJSON) (string, error) {
	logf("%s[4/5]%s client jar...", ansiCyan, ansiDim)
	dest := filepath.Join("versions", mcVersion, "client.jar")
	if err := download(vj.Downloads.Client.URL, dest); err != nil {
		return "", err
	}
	return dest, nil
}

// ==== auth ====

func authOnline() (user, uuid, token string, err error) {
	// shells the authlib wrapper (see authlib-wrapper/AuthHelper.java)
	home, _ := os.UserHomeDir()
	cp := strings.Join([]string{
		filepath.Join(home, ".gradle", "caches", "modules-2", "files-2.1", "com.mojang", "authlib"), // best-effort
		"authlib-wrapper/authlib-wrapper.jar",
	}, string(os.PathListSeparator))
	out, err := exec.Command("java", "-cp", cp, "AuthHelper").CombinedOutput()
	if err != nil {
		return "", "", "", fmt.Errorf("authlib: %v (%s)", err, strings.TrimSpace(string(out)))
	}
	parts := strings.SplitN(strings.TrimSpace(string(out)), "|", 3)
	if len(parts) != 3 {
		return "", "", "", fmt.Errorf("authlib output malformed")
	}
	return parts[0], parts[1], parts[2], nil
}

// ==== launch ====

func launch(vj *versionJSON, clientJar, user, uuid, token string) error {
	logf("%s[5/5]%s launching Voidfall Client...", ansiCyan, ansiDim)
	gameDir := filepath.Join("instances", instanceName)
	for _, d := range []string{gameDir, filepath.Join(gameDir, "mods"), filepath.Join(gameDir, "config", "voidfall")} {
		if err := os.MkdirAll(d, 0o755); err != nil {
			return err
		}
	}
	// mods into the instance
	for _, j := range []string{modJar, apiJar} {
		if _, err := os.Stat(j); err == nil {
			dst := filepath.Join(gameDir, "mods", filepath.Base(j))
			if _, err := os.Stat(dst); err != nil {
				data, err := os.ReadFile(j)
				if err == nil {
					_ = os.WriteFile(dst, data, 0o644)
				}
			}
		}
	}

	var libs []string
	_ = filepath.Walk("libraries", func(p string, info os.FileInfo, err error) error {
		if err == nil && strings.HasSuffix(p, ".jar") {
			libs = append(libs, p)
		}
		return nil
	})
	cp := []string{clientJar}
	cp = append(cp, libs...)
	cp = append(cp, loaderJar, filepath.Join(gameDir, "mods", filepath.Base(modJar)),
		filepath.Join(gameDir, "mods", filepath.Base(apiJar)))
	sep := ";"
	if runtime.GOOS != "windows" {
		sep = ":"
	}
	args := []string{
		"-Xmx2G", "-Xms512M",
		"-Dfabric.loader.brand=Voidfall",
		"-Dfabric.loader.version=0.16.5",
		"-cp", strings.Join(cp, sep),
		"net.fabricmc.loader.impl.launch.knot.KnotClient",
		"--username", user,
		"--uuid", uuid,
		"--accessToken", token,
		"--version", mcVersion,
		"--gameDir", gameDir,
		"--assetsDir", "assets",
		"--assetIndex", vj.AssetIndex.ID,
		"--userType", "msa",
		"--versionType", "release",
	}
	if runtime.GOOS == "darwin" {
		args = append([]string{"-XstartOnFirstThread"}, args...)
	}
	cmd := exec.Command("java", args...)
	cmd.Stdout = os.Stdout
	cmd.Stderr = os.Stderr
	return cmd.Run()
}

// ==== LLM config (longtermgoal LLM screen) ====

func writeLLMConfig(enabled bool, model string) {
	dir := filepath.Join("instances", instanceName, "config", "voidfall")
	_ = os.MkdirAll(dir, 0o755)
	cfg := fmt.Sprintf("{\n  \"enabled\": %t,\n  \"model\": \"%s\",\n  \"endpoint\": \"http://localhost:11434\"\n}\n", enabled, model)
	_ = os.WriteFile(filepath.Join(dir, "llm.json"), []byte(cfg), 0o644)
}

// ==== TUI (stdlib, black-lock palette) ====

func banner() {
	fmt.Printf("%s%s", ansiBg, ansiCyan)
	fmt.Println("  __      __            _      __                 ")
	fmt.Println("  \\ \\ /\\ / /__ _   _ ___| |_   \\ \\ _   _ _ __   ___ ")
	fmt.Println("   \\ V  V / _ \\ | | / __| __|___\\ \\ | | | '_ \\ / _ \\")
	fmt.Println("    \\ /\\  / (_) | |_| \\__ \\ ||_____\\ \\ |_| | | | |  __/")
	fmt.Println("     \\/  \\/ \\___/ \\__,_|___/\\__|    \\_\\__,_|_| |_|\\___|")
	fmt.Printf("%s  deep void terminal // launcher v0.1%s\n\n", ansiDim, ansiReset)
}

func menu() string {
	fmt.Printf("%s[1]%s play    %s[2]%s offline play    %s[3]%s AI: enable qwen2.5:1.5b    %s[4]%s AI: disable    %s[q]%s quit",
		ansiCyan, ansiText, ansiCyan, ansiText, ansiCyan, ansiText, ansiCyan, ansiText, ansiCyan, ansiText)
	fmt.Printf("\n%s> %s", ansiDim, ansiReset)
	r := bufio.NewReader(os.Stdin)
	line, _ := r.ReadString('\n')
	return strings.TrimSpace(line)
}

func main() {
	_ = os.MkdirAll("logs", 0o755)
	f, err := os.OpenFile(filepath.Join("logs", "launcher.log"), os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
	if err == nil {
		logFile = f
		defer f.Close()
	}
	banner()

	for {
		switch menu() {
		case "1", "2":
			start := time.Now()
			vj, _, err := fetchVersion()
			if err != nil {
				logf("%sFAIL manifest: %v%s", ansiRed, err, ansiReset)
				continue
			}
			if err := downloadLibraries(vj); err != nil {
				logf("%sFAIL libraries: %v%s", ansiRed, err, ansiReset)
				continue
			}
			if err := downloadAssets(vj); err != nil {
				logf("%sFAIL assets: %v%s", ansiRed, err, ansiReset)
				continue
			}
			clientJar, err := downloadClient(vj)
			if err != nil {
				logf("%sFAIL client: %v%s", ansiRed, err, ansiReset)
				continue
			}
			user, uuid, token := "Player", "00000000-0000-0000-0000-000000000000", "0"
			if menu_choice := "1"; menu_choice == "1" {
				logf("%sauth%s authlib wrapper (offline fallback in scaffold)...", ansiCyan, ansiDim)
				if u, id, t, err := authOnline(); err == nil {
					user, uuid, token = u, id, t
				} else {
					logf("%sonline auth unavailable — offline mode%s", ansiDim, ansiReset)
				}
			}
			logf("%sREADY in %.1fs — descending...%s", ansiOK, time.Since(start).Seconds(), ansiReset)
			if err := launch(vj, clientJar, user, uuid, token); err != nil {
				logf("%sgame exited: %v%s", ansiRed, err, ansiReset)
			}
		case "3":
			writeLLMConfig(true, "qwen2.5:1.5b")
			logf("%sAI enabled -> instances/%s/config/voidfall/llm.json%s", ansiOK, instanceName, ansiReset)
		case "4":
			writeLLMConfig(false, "")
			logf("%sAI disabled (zero overhead)%s", ansiOK, instanceName, ansiReset)
		case "q", "Q":
			return
		}
	}
}
