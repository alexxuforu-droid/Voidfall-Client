package main

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"sort"
	"strings"
)

const modrinthAPI = "https://api.modrinth.com/v2"

type modSearchResponse struct {
	Hits []modrinthProject `json:"hits"`
}
type curseForgeProject struct {
	ID      int    `json:"id"`
	Name    string `json:"name"`
	Summary string `json:"summary"`
	Logo    struct {
		URL string `json:"url"`
	} `json:"logo"`
	DownloadCount int64 `json:"downloadCount"`
}
type modrinthProject struct {
	ProjectID   string `json:"project_id"`
	Slug        string `json:"slug"`
	Title       string `json:"title"`
	Description string `json:"description"`
	IconURL     string `json:"icon_url"`
	Downloads   int64  `json:"downloads"`
	Followers   int64  `json:"follows"`
}
type modrinthVersion struct {
	ID            string `json:"id"`
	Name          string `json:"name"`
	VersionNumber string `json:"version_number"`
	Files         []struct {
		Filename string `json:"filename"`
		URL      string `json:"url"`
		Hashes   struct {
			SHA1 string `json:"sha1"`
		} `json:"hashes"`
		Primary bool `json:"primary"`
	} `json:"files"`
	Dependencies []struct {
		ProjectID string `json:"project_id"`
		Type      string `json:"dependency_type"`
	} `json:"dependencies"`
}
type installedMod struct {
	Filename string `json:"filename"`
	Size     int64  `json:"size"`
}

func modHTTPGet(path string, out interface{}) error {
	req, err := http.NewRequest("GET", modrinthAPI+path, nil)
	if err != nil {
		return err
	}
	req.Header.Set("User-Agent", "VoidfallLauncher/3.0 (local launcher)")
	resp, err := (&http.Client{}).Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 400 {
		return fmt.Errorf("Modrinth returned HTTP %d", resp.StatusCode)
	}
	return json.NewDecoder(resp.Body).Decode(out)
}

func curseForgeGet(path, apiKey string, out interface{}) error {
	if strings.TrimSpace(apiKey) == "" {
		return fmt.Errorf("CurseForge API key not configured in Settings")
	}
	req, err := http.NewRequest("GET", "https://api.curseforge.com/v1"+path, nil)
	if err != nil {
		return err
	}
	req.Header.Set("x-api-key", apiKey)
	req.Header.Set("Accept", "application/json")
	resp, err := (&http.Client{}).Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 400 {
		return fmt.Errorf("CurseForge returned HTTP %d", resp.StatusCode)
	}
	return json.NewDecoder(resp.Body).Decode(out)
}

func installedMods() []installedMod {
	entries, _ := os.ReadDir(p(root, "instances", "default", "mods"))
	out := make([]installedMod, 0, len(entries))
	for _, e := range entries {
		if e.IsDir() || !strings.HasSuffix(strings.ToLower(e.Name()), ".jar") {
			continue
		}
		info, err := e.Info()
		if err != nil {
			continue
		}
		out = append(out, installedMod{Filename: e.Name(), Size: info.Size()})
	}
	sort.Slice(out, func(i, j int) bool { return strings.ToLower(out[i].Filename) < strings.ToLower(out[j].Filename) })
	return out
}

func safeModFilename(name string) (string, error) {
	clean := filepath.Base(name)
	if clean != name || clean == "." || clean == ".." || !strings.HasSuffix(strings.ToLower(clean), ".jar") {
		return "", fmt.Errorf("invalid mod filename")
	}
	return clean, nil
}

func trustedModURL(raw string) bool {
	u, err := url.Parse(raw)
	if err != nil || u.Scheme != "https" {
		return false
	}
	h := strings.ToLower(u.Hostname())
	return h == "cdn.modrinth.com" || h == "cdn-raw.modrinth.com" || h == "edge.forgecdn.net" || strings.HasSuffix(h, ".forgecdn.net")
}

func installModrinthProject(projectID string, seen map[string]bool) error {
	if seen[projectID] {
		return nil
	}
	seen[projectID] = true
	var versions []modrinthVersion
	path := "/project/" + url.PathEscape(projectID) + "/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%221.21.1%22%5D"
	if err := modHTTPGet(path, &versions); err != nil || len(versions) == 0 {
		if err == nil {
			err = fmt.Errorf("dependency %s has no compatible release", projectID)
		}
		return err
	}
	v := versions[0]
	filename, downloadURL, sha1 := "", "", ""
	for _, f := range v.Files {
		if f.Primary || downloadURL == "" {
			filename, downloadURL, sha1 = f.Filename, f.URL, f.Hashes.SHA1
		}
	}
	name, err := safeModFilename(filename)
	if err != nil || downloadURL == "" || !trustedModURL(downloadURL) {
		return fmt.Errorf("dependency %s returned an invalid file", projectID)
	}
	if err := download(downloadURL, p(root, "instances", "default", "mods", name), sha1); err != nil {
		return err
	}
	for _, dep := range v.Dependencies {
		if dep.Type == "required" && dep.ProjectID != "" {
			if err := installModrinthProject(dep.ProjectID, seen); err != nil {
				return err
			}
		}
	}
	return nil
}

func installCurseForgeDependencies(projectID, key string, seen map[string]bool) error {
	if seen[projectID] {
		return nil
	}
	seen[projectID] = true
	var raw struct {
		Data []struct {
			FileName    string `json:"fileName"`
			DownloadURL string `json:"downloadUrl"`
			Hashes      []struct {
				Value string `json:"value"`
				Algo  int    `json:"algo"`
			} `json:"hashes"`
			Dependencies []struct {
				ModID        int `json:"modId"`
				RelationType int `json:"relationType"`
			} `json:"dependencies"`
		} `json:"data"`
	}
	if err := curseForgeGet("/mods/"+url.PathEscape(projectID)+"/files?gameVersion=1.21.1&modLoaderType=4&pageSize=1", key, &raw); err != nil {
		return err
	}
	if len(raw.Data) == 0 {
		return fmt.Errorf("dependency %s has no compatible release", projectID)
	}
	if !trustedModURL(raw.Data[0].DownloadURL) {
		return fmt.Errorf("dependency returned an untrusted download URL")
	}
	f := raw.Data[0]
	name, err := safeModFilename(f.FileName)
	if err != nil || f.DownloadURL == "" || !trustedModURL(f.DownloadURL) {
		return fmt.Errorf("dependency returned an invalid file")
	}
	sha1 := ""
	for _, h := range f.Hashes {
		if h.Algo == 1 {
			sha1 = h.Value
		}
	}
	if err := download(f.DownloadURL, p(root, "instances", "default", "mods", name), sha1); err != nil {
		return err
	}
	for _, dep := range raw.Data[0].Dependencies {
		if dep.RelationType == 3 && dep.ModID > 0 {
			if err := installCurseForgeDependencies(fmt.Sprint(dep.ModID), key, seen); err != nil {
				return err
			}
		}
	}
	return nil
}

func registerModRoutes(a *App, mux *http.ServeMux) {
	mux.HandleFunc("GET /api/mods/installed", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]interface{}{"mods": installedMods()})
	})
	mux.HandleFunc("GET /api/mods/search", func(w http.ResponseWriter, r *http.Request) {
		q := strings.TrimSpace(r.URL.Query().Get("q"))
		if r.URL.Query().Get("source") == "curseforge" {
			a.mu.Lock()
			key := a.settings.CurseForgeAPIKey
			a.mu.Unlock()
			var raw struct {
				Data []curseForgeProject `json:"data"`
			}
			path := "/mods/search?gameId=432&classId=6&gameVersion=1.21.1&modLoaderType=4&pageSize=24&searchFilter=" + url.QueryEscape(q)
			if err := curseForgeGet(path, key, &raw); err != nil {
				writeJSON(w, 502, map[string]string{"error": err.Error()})
				return
			}
			out := modSearchResponse{Hits: make([]modrinthProject, 0, len(raw.Data))}
			for _, m := range raw.Data {
				out.Hits = append(out.Hits, modrinthProject{ProjectID: fmt.Sprint(m.ID), Title: m.Name, Description: m.Summary, IconURL: m.Logo.URL, Downloads: m.DownloadCount})
			}
			writeJSON(w, 200, out)
			return
		}
		path := "/search?" + url.Values{"query": []string{q}, "facets": []string{`[["project_type:mod"],["versions:1.21.1"],["loaders:fabric"]]`}, "limit": []string{"24"}}.Encode()
		var result modSearchResponse
		if err := modHTTPGet(path, &result); err != nil {
			writeJSON(w, 502, map[string]string{"error": err.Error()})
			return
		}
		writeJSON(w, 200, result)
	})
	mux.HandleFunc("POST /api/mods/install", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			ProjectID string `json:"projectId"`
			Source    string `json:"source"`
		}
		if err := readBody(r, &req); err != nil || req.ProjectID == "" || strings.ContainsAny(req.ProjectID, `/\\`) {
			writeJSON(w, 400, map[string]string{"error": "projectId required"})
			return
		}
		if req.Source == "curseforge" {
			a.mu.Lock()
			key := a.settings.CurseForgeAPIKey
			a.mu.Unlock()
			var raw struct {
				Data []struct {
					FileName    string `json:"fileName"`
					DownloadURL string `json:"downloadUrl"`
					Hashes      []struct {
						Value string `json:"value"`
						Algo  int    `json:"algo"`
					} `json:"hashes"`
					Dependencies []struct {
						ModID        int `json:"modId"`
						RelationType int `json:"relationType"`
					} `json:"dependencies"`
				} `json:"data"`
			}
			if err := curseForgeGet("/mods/"+url.PathEscape(req.ProjectID)+"/files?gameVersion=1.21.1&modLoaderType=4&pageSize=1", key, &raw); err != nil || len(raw.Data) == 0 {
				if err == nil {
					err = fmt.Errorf("no CurseForge Fabric 1.21.1 file found")
				}
				writeJSON(w, 404, map[string]string{"error": err.Error()})
				return
			}
			f := raw.Data[0]
			name, err := safeModFilename(f.FileName)
			if err != nil || f.DownloadURL == "" || !trustedModURL(f.DownloadURL) {
				writeJSON(w, 502, map[string]string{"error": "CurseForge returned an invalid file"})
				return
			}
			sha1 := ""
			for _, h := range f.Hashes {
				if h.Algo == 1 {
					sha1 = h.Value
				}
			}
			if err := download(f.DownloadURL, p(root, "instances", "default", "mods", name), sha1); err != nil {
				writeJSON(w, 502, map[string]string{"error": err.Error()})
				return
			}
			seen := map[string]bool{req.ProjectID: true}
			for _, dep := range f.Dependencies {
				if dep.RelationType == 3 && dep.ModID > 0 {
					if err := installCurseForgeDependencies(fmt.Sprint(dep.ModID), key, seen); err != nil {
						writeJSON(w, 502, map[string]string{"error": "dependency install failed: " + err.Error()})
						return
					}
				}
			}
			a.slog("OK", "installed CurseForge mod "+name)
			writeJSON(w, 200, map[string]interface{}{"filename": name, "mods": installedMods()})
			return
		}
		var versions []modrinthVersion
		path := "/project/" + url.PathEscape(req.ProjectID) + "/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%221.21.1%22%5D"
		if err := modHTTPGet(path, &versions); err != nil || len(versions) == 0 {
			if err == nil {
				err = fmt.Errorf("no Fabric 1.21.1 release found")
			}
			writeJSON(w, 404, map[string]string{"error": err.Error()})
			return
		}
		v := versions[0]
		var file struct {
			Filename, URL string
			Hashes        struct {
				SHA1 string `json:"sha1"`
			} `json:"hashes"`
			Primary bool `json:"primary"`
		}
		for _, f := range v.Files {
			if f.Primary || file.URL == "" {
				file.Filename, file.URL, file.Hashes.SHA1, file.Primary = f.Filename, f.URL, f.Hashes.SHA1, f.Primary
			}
		}
		name, err := safeModFilename(file.Filename)
		if err != nil || file.URL == "" || !trustedModURL(file.URL) {
			writeJSON(w, 502, map[string]string{"error": "Modrinth returned an invalid file"})
			return
		}
		dest := p(root, "instances", "default", "mods", name)
		if err := download(file.URL, dest, file.Hashes.SHA1); err != nil {
			writeJSON(w, 502, map[string]string{"error": err.Error()})
			return
		}
		seen := map[string]bool{req.ProjectID: true}
		for _, dep := range v.Dependencies {
			if dep.Type == "required" && dep.ProjectID != "" {
				if err := installModrinthProject(dep.ProjectID, seen); err != nil {
					writeJSON(w, 502, map[string]string{"error": "dependency install failed: " + err.Error()})
					return
				}
			}
		}
		a.slog("OK", "installed mod "+name)
		writeJSON(w, 200, map[string]interface{}{"filename": name, "version": v.VersionNumber, "mods": installedMods()})
	})
	mux.HandleFunc("POST /api/mods/remove", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Filename string `json:"filename"`
		}
		if err := readBody(r, &req); err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		name, err := safeModFilename(req.Filename)
		if err != nil {
			writeJSON(w, 400, map[string]string{"error": err.Error()})
			return
		}
		if strings.HasPrefix(strings.ToLower(name), "void-client-") || strings.EqualFold(name, apiJarName) {
			writeJSON(w, 400, map[string]string{"error": "core launcher mods cannot be removed"})
			return
		}
		if err := os.Remove(p(root, "instances", "default", "mods", name)); err != nil && !os.IsNotExist(err) {
			writeJSON(w, 500, map[string]string{"error": err.Error()})
			return
		}
		a.slog("INFO", "removed mod "+name)
		writeJSON(w, 200, map[string]interface{}{"mods": installedMods()})
	})
}
