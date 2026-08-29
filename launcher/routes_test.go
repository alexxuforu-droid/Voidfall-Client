package main

import (
	"bytes"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestGameLaunchRouteRejectsInvalidRequestsSynchronously(t *testing.T) {
	app := &App{hub: newHub()}
	mux := http.NewServeMux()
	registerRoutes(app, mux)

	for _, body := range []string{
		"{not-json}",
		`{"serverAddr":"https://example.test"}`,
		`{"serverAddr":"example.test:65536"}`,
	} {
		req := httptest.NewRequest(http.MethodPost, "/api/game/launch", bytes.NewBufferString(body))
		req.Header.Set("Content-Type", "application/json")
		res := httptest.NewRecorder()
		mux.ServeHTTP(res, req)
		if res.Code != http.StatusBadRequest {
			t.Fatalf("body %s returned %d, want 400", body, res.Code)
		}
		if !strings.Contains(res.Body.String(), "error") {
			t.Fatalf("body %s returned no error payload: %s", body, res.Body.String())
		}
	}
}

func TestAITestRouteRejectsInvalidModelSynchronously(t *testing.T) {
	app := &App{hub: newHub()}
	mux := http.NewServeMux()
	registerRoutes(app, mux)

	req := httptest.NewRequest(http.MethodPost, "/api/ai/test", bytes.NewBufferString(`{"model":""}`))
	req.Header.Set("Content-Type", "application/json")
	res := httptest.NewRecorder()
	mux.ServeHTTP(res, req)

	if res.Code != http.StatusBadRequest {
		t.Fatalf("invalid model returned %d, want 400", res.Code)
	}
}
