package main

import (
	"archive/zip"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const manifestURL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

type mojangManifest struct {
	Versions []struct {
		ID   string `json:"id"`
		URL  string `json:"url"`
		Type string `json:"type"`
	} `json:"versions"`
}

type mojangVersion struct {
	Downloads struct {
		Client struct {
			URL  string `json:"url"`
			SHA1 string `json:"sha1"`
			Size int64  `json:"size"`
		} `json:"client"`
	} `json:"downloads"`
	Libraries  []mojangLibrary `json:"libraries"`
	AssetIndex struct {
		ID  string `json:"id"`
		URL string `json:"url"`
	} `json:"assetIndex"`
	JavaVersion struct {
		MajorVersion int `json:"majorVersion"`
	} `json:"javaVersion"`
}

type mojangLibrary struct {
	Name      string    `json:"name"`
	URL       string    `json:"url"` // legacy maven base
	Rules     []libRule `json:"rules"`
	Downloads struct {
		Artifact *struct {
			Path string `json:"path"`
			SHA1 string `json:"sha1"`
			Size int64  `json:"size"`
			URL  string `json:"url"`
		} `json:"artifact"`
		Classifiers map[string]struct {
			Path string `json:"path"`
			SHA1 string `json:"sha1"`
			URL  string `json:"url"`
		} `json:"classifiers"`
	} `json:"downloads"`
}

type libRule struct {
	Action string `json:"action"`
	OS     struct {
		Name string `json:"name"`
	} `json:"os"`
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

func ruleAllows(rules []libRule) bool {
	if len(rules) == 0 {
		return true
	}
	allow := false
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

func findModJar() string {
	return findModArtifact().Path
}

type modArtifact struct {
	Path  string
	Build int
}

// findModArtifact is the single source of truth for the client jar used by
// both the launcher status screen and the game process. Build number wins;
// mtime breaks ties so a rebuilt artifact can never lose to an older copy.
func findModArtifact() modArtifact {
	matches, _ := filepath.Glob(p("build", "libs", "void-client-*-b*.jar"))
	best := modArtifact{Build: -1}
	for _, m := range matches {
		base := filepath.Base(m)
		if strings.HasSuffix(base, "-sources.jar") {
			continue
		}
		i := strings.LastIndex(base, "-b")
		n := 0
		ok := i >= 0
		for _, c := range base[i+2 : len(base)-4] {
			if c < '0' || c > '9' {
				ok = false
				break
			}
			n = n*10 + int(c-'0')
		}
		if !ok {
			continue
		}
		if n > best.Build {
			best = modArtifact{Path: m, Build: n}
			continue
		}
		if n == best.Build {
			old, oldErr := os.Stat(best.Path)
			fresh, freshErr := os.Stat(m)
			if freshErr == nil && (oldErr != nil || fresh.ModTime().After(old.ModTime())) {
				best.Path = m
			}
		}
	}
	return best
}

// ensureVersion downloads/verifies everything needed to launch: version json,
// client jar, libraries (+ native extraction), assets + asset index, and the
// Fabric loader's own runtime dependencies.
func (a *App) ensureVersion() error {
	a.prepMu.Lock()
	defer a.prepMu.Unlock()
	a.setGame(func(g *GameState) { g.Status, g.Err = "preparing", "" })

	vj, err := fetchVersionJSON()
	if err != nil {
		return fmt.Errorf("manifest: %w", err)
	}
	if err := a.downloadLibraries(vj); err != nil {
		return fmt.Errorf("libraries: %w", err)
	}
	if err := a.downloadAssets(vj); err != nil {
		return fmt.Errorf("assets: %w", err)
	}
	if err := downloadClientJar(vj); err != nil {
		return fmt.Errorf("client jar: %w", err)
	}
	if err := extractNatives(vj); err != nil {
		return fmt.Errorf("natives: %w", err)
	}
	if err := a.downloadFabricLoaderDeps(); err != nil {
		return fmt.Errorf("fabric loader deps: %w", err)
	}
	if modJar := findModJar(); modJar == "" {
		a.slog("WARN", "no void-client jar in build/libs — game will launch without the mod")
	}
	return nil
}

// fabricLoaderDep is a runtime dependency of fabric-loader that the vanilla
// library list doesn't carry. Knot's verifyClasspath REQUIRES the ASM jars
// to be present exactly once; shipping zero copies crashed every launch
// with "duplicate ASM classes found on classpath:" (an empty-list variant
// of the duplicate check — size 0 != 1). The coordinates + hashes come
// straight from Fabric's launch metadata (meta.fabricmc.net v2) for
// loader 0.16.5.
type fabricLoaderDep struct {
	groupID, artifactID, version, sha1 string
}

var fabricLoaderDeps = []fabricLoaderDep{
	{"org.ow2.asm", "asm", "9.10.1", "ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236"},
	{"org.ow2.asm", "asm-analysis", "9.10.1", "8d49f14d51f632cb1d87c88d1ceaf50db0d8af1b"},
	{"org.ow2.asm", "asm-commons", "9.10.1", "4229e4c55fd8e01c23f9fe9884075cc628aacc50"},
	{"org.ow2.asm", "asm-tree", "9.10.1", "e244332a17564c1d1572449399a842de35881be2"},
	{"org.ow2.asm", "asm-util", "9.10.1", "7bb9d450e8d4cbf9f9e04096c44bbfe7fba80b15"},
	{"net.fabricmc", "sponge-mixin", "0.17.4+mixin.0.8.7", "5f66cc9f59b8efaa942155a3d5a30599bf6640dd"},
	// Intermediary mappings for the game version. Knot's LibClassifier
	// looks for a classpath jar named intermediary-<mcVersion>.jar; without
	// it mods are NOT remapped from intermediary to obfuscated at runtime
	// and every entrypoint dies with ClassNotFoundException: net.minecraft.class_XXXX
	// (the 2026-09-02 05:25 crash). Sha1 from maven.fabricmc.net.
	{"net.fabricmc", "intermediary", mcVersion, "4b96f58657aa282efa6bb8ae9369c2d42cf96e8c"},
}

// downloadFabricLoaderDeps fetches the loader's runtime deps from Fabric's
// maven mirror into libraries/, verifying each sha1. Idempotent — existing
// correct files are skipped by download().
func (a *App) downloadFabricLoaderDeps() error {
	const mavenBase = "https://maven.fabricmc.net/"
	total := uint64(len(fabricLoaderDeps))
	for i, dep := range fabricLoaderDeps {
		groupPath := strings.ReplaceAll(dep.groupID, ".", "/")
		// sponge-mixin's version contains '+' which is literal in the path.
		artifactFile := dep.artifactID + "-" + dep.version + ".jar"
		url := mavenBase + groupPath + "/" + dep.artifactID + "/" + dep.version + "/" + artifactFile
		dest := p("libraries", groupPath, dep.artifactID, dep.version, artifactFile)
		if err := download(url, dest, dep.sha1); err != nil {
			return fmt.Errorf("%s:%s: %w", dep.groupID, dep.artifactID, err)
		}
		a.progress("loader deps", uint64(i+1), total)
	}
	return nil
}

func fetchVersionJSON() (*mojangVersion, error) {
	cachePath := p("versions", mcVersion, mcVersion+".json")
	if b, err := os.ReadFile(cachePath); err == nil {
		var vj mojangVersion
		if json.Unmarshal(b, &vj) == nil && vj.Downloads.Client.URL != "" {
			return &vj, nil // offline-safe cache; refreshed below when online
		}
	}
	raw, err := httpGetBytes(manifestURL)
	if err != nil {
		if b, e2 := os.ReadFile(cachePath); e2 == nil {
			var vj mojangVersion
			if json.Unmarshal(b, &vj) == nil {
				return &vj, nil
			}
		}
		return nil, err
	}
	var m mojangManifest
	if err := json.Unmarshal(raw, &m); err != nil {
		return nil, err
	}
	vURL := ""
	for _, v := range m.Versions {
		if v.ID == mcVersion {
			vURL = v.URL
			break
		}
	}
	if vURL == "" {
		return nil, fmt.Errorf("%s not in manifest", mcVersion)
	}
	raw, err = httpGetBytes(vURL)
	if err != nil {
		return nil, err
	}
	var vj mojangVersion
	if err := json.Unmarshal(raw, &vj); err != nil {
		return nil, err
	}
	if err := saveJSON(cachePath, vj); err != nil {
		return nil, err
	}
	return &vj, nil
}

func (a *App) downloadLibraries(vj *mojangVersion) error {
	type job struct{ url, dest, sha1 string }
	var jobs []job
	for _, lib := range vj.Libraries {
		if !ruleAllows(lib.Rules) {
			continue
		}
		if art := lib.Downloads.Artifact; art != nil && art.URL != "" {
			jobs = append(jobs, job{art.URL, p("libraries", filepath.FromSlash(art.Path)), art.SHA1})
		} else if lib.URL != "" && lib.Downloads.Artifact == nil {
			// legacy coordinate fallback
			parts := strings.Split(lib.Name, ":")
			if len(parts) != 3 {
				continue
			}
			path := strings.ReplaceAll(parts[0], ".", "/") + "/" + parts[1] + "/" + parts[2] +
				"/" + parts[1] + "-" + parts[2] + ".jar"
			jobs = append(jobs, job{strings.TrimSuffix(lib.URL, "/") + "/" + path, p("libraries", filepath.FromSlash(path)), ""})
		}
	}
	total := uint64(len(jobs))
	var done atomic.Uint64
	failCh := make(chan error, 8)
	sem := make(chan struct{}, 12)
	var wg sync.WaitGroup
	for _, j := range jobs {
		wg.Add(1)
		go func(j job) {
			defer wg.Done()
			sem <- struct{}{}
			defer func() { <-sem }()
			if err := download(j.url, j.dest, j.sha1); err != nil {
				select {
				case failCh <- err:
				default:
				}
			}
			d := done.Add(1)
			if d%10 == 0 || d == total {
				a.progress("libraries", d, total)
			}
		}(j)
	}
	wg.Wait()
	close(failCh)
	if err := <-failCh; err != nil {
		return err
	}
	return nil
}

func (a *App) downloadAssets(vj *mojangVersion) error {
	raw, err := httpGetBytes(vj.AssetIndex.URL)
	if err != nil {
		return err
	}
	idxDir := p("assets", "indexes")
	if err := os.MkdirAll(idxDir, 0o755); err != nil {
		return err
	}
	indexPath := p(idxDir, vj.AssetIndex.ID+".json")
	if _, err := os.Stat(indexPath); err != nil {
		if err := os.WriteFile(indexPath, raw, 0o644); err != nil {
			return err
		}
	}
	var ai struct {
		Objects map[string]struct {
			Hash string `json:"hash"`
			Size int64  `json:"size"`
		} `json:"objects"`
	}
	if err := json.Unmarshal(raw, &ai); err != nil {
		return err
	}
	total := uint64(len(ai.Objects))
	done := atomic.Uint64{}
	lastPub := atomic.Int64{}
	sem := make(chan struct{}, 16)
	var wg sync.WaitGroup
	for _, obj := range ai.Objects {
		h := obj.Hash
		dest := p("assets", "objects", h[:2], h)
		if st, err := os.Stat(dest); err == nil && (obj.Size <= 0 || st.Size() == obj.Size) {
			done.Add(1)
			continue
		}
		wg.Add(1)
		go func(h string) {
			defer wg.Done()
			sem <- struct{}{}
			defer func() { <-sem }()
			u := "https://resources.download.minecraft.net/" + h[:2] + "/" + h
			_ = download(u, p("assets", "objects", h[:2], h), "")
			d := done.Add(1)
			now := time.Now().UnixMilli()
			if now-lastPub.Load() > 300 || d == total {
				lastPub.Store(now)
				a.progress("assets", d, total)
			}
		}(h)
	}
	wg.Wait()
	return nil
}

func downloadClientJar(vj *mojangVersion) error {
	dest := p("versions", mcVersion, "client.jar")
	st, err := os.Stat(dest)
	if err == nil && vj.Downloads.Client.Size > 0 && st.Size() == vj.Downloads.Client.Size {
		return nil
	}
	return download(vj.Downloads.Client.URL, dest, vj.Downloads.Client.SHA1)
}

// extractNatives unpacks platform-native jars into versions/<mc>/natives/.
func extractNatives(vj *mojangVersion) error {
	want := ":natives-" + mapOS()
	dir := p("versions", mcVersion, "natives")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return err
	}
	for _, lib := range vj.Libraries {
		if !ruleAllows(lib.Rules) || !strings.HasSuffix(lib.Name, want) {
			continue
		}
		var path string
		if art := lib.Downloads.Artifact; art != nil {
			path = p("libraries", filepath.FromSlash(art.Path))
		} else if c, ok := lib.Downloads.Classifiers[mapOS()]; ok {
			path = p("libraries", filepath.FromSlash(c.Path))
		} else {
			continue
		}
		r, err := zip.OpenReader(path)
		if err != nil {
			continue // optional native pack missing — LWJGL may still resolve from classpath
		}
		for _, f := range r.File {
			name := f.Name
			if f.FileInfo().IsDir() || strings.HasPrefix(name, "META-INF") {
				continue
			}
			ext := strings.ToLower(filepath.Ext(name))
			if ext != ".dll" && ext != ".so" && ext != ".dylib" {
				continue
			}
			out, err := os.Create(p(dir, filepath.Base(name)))
			if err != nil {
				continue
			}
			rc, err := f.Open()
			if err != nil {
				out.Close()
				continue
			}
			_, _ = io.Copy(out, rc)
			rc.Close()
			out.Close()
		}
		r.Close()
	}
	return nil
}

func mapOS() string {
	switch runtime.GOOS {
	case "windows":
		return "windows"
	case "darwin":
		return "macos"
	default:
		return "linux"
	}
}

// small indirections to keep imports tidy
func httpGetBytes(url string) ([]byte, error) {
	resp, err := http.Get(url)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return nil, fmt.Errorf("HTTP %d for %s", resp.StatusCode, url)
	}
	return io.ReadAll(resp.Body)
}
