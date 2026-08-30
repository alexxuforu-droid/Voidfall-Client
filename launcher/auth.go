package main

import (
	"crypto/md5"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"strings"
	"sync"
	"time"
)

// ============================== MSA device-code flow ==============================
//
// Two interchangeable front-doors, both ending in the same XBL->XSTS->MC chain:
//  1. default: legacy login.live.com endpoints with the official Minecraft Java
//     title client id (00000000402b5328) — no Azure registration required.
//  2. custom: login.microsoftonline.com/consumers v2 endpoint with a user
//     registered Azure app (client id set in Settings), scope XboxLive.signin.

type deviceCodeResp struct {
	DeviceCode         string `json:"device_code"`
	UserCode           string `json:"user_code"`
	VerificationURI    string `json:"verification_uri"`
	VerificationURIFull string `json:"verification_uri_full"`
	ExpiresIn          int    `json:"expires_in"`
	Interval           int    `json:"interval"`
	Message            string `json:"message"`
	Error              string `json:"error"`
	ErrorDescription   string `json:"error_description"`
}

type tokenResp struct {
	TokenType    string `json:"token_type"`
	Scope        string `json:"scope"`
	AccessToken  string `json:"access_token"`
	RefreshToken string `json:"refresh_token"`
	ExpiresIn    int64  `json:"expires_in"`
	Error        string `json:"error"`
	ErrorDesc    string `json:"error_description"`
}

func (a *App) msaClientID() (string, bool) { // (clientID, isLegacyTitle)
	a.mu.Lock()
	defer a.mu.Unlock()
	if c := a.settings.CustomMsClientID; strings.TrimSpace(c) != "" {
		return strings.TrimSpace(c), false
	}
	return javaTitleClientID, true
}

func (a *App) authPublish() {
	a.mu.Lock()
	f := a.authFlow
	a.mu.Unlock()
	a.hub.pub("auth", f)
}

func (a *App) msaDeviceFlow() {
	clientID, legacy := a.msaClientID()

	a.mu.Lock()
	cancelled := a.authFlow.Active && !a.authCancel
	a.authCancel = false
	a.authFlow = AuthFlow{Active: true}
	a.mu.Unlock()
	_ = cancelled

	var dc deviceCodeResp
	var err error
	scope := titleAuthScope
	tokenURL := "https://login.live.com/oauth20_token.srf"
	deviceURL := "https://login.live.com/oauth20_connect.srf"
	grant := "urn:ietf:params:oauth:grant-type:device_code"
	if legacy {
		dc, err = requestDeviceCodeLegacy(deviceURL, clientID, scope)
	} else {
		deviceURL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
		tokenURL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
		scope = "XboxLive.signin offline_access"
		dc, err = requestDeviceCodeV2(deviceURL, clientID, scope)
	}
	if err != nil {
		a.mu.Lock()
		a.authFlow = AuthFlow{Active: false, Error: err.Error()}
		a.mu.Unlock()
		a.authPublish()
		return
	}

	a.mu.Lock()
	a.authFlow.UserCode = dc.UserCode
	a.authFlow.URL = dc.VerificationURIFull
	if a.authFlow.URL == "" {
		a.authFlow.URL = dc.VerificationURI
	}
	a.mu.Unlock()
	a.authPublish()
	a.slog("INFO", "MSA sign-in code "+dc.UserCode)

	interval := time.Duration(dc.Interval) * time.Second
	if interval < 3*time.Second {
		interval = 3 * time.Second
	}
	deadline := time.Now().Add(time.Duration(dc.ExpiresIn) * time.Second)
	if deadline.Before(time.Now().Add(5 * time.Minute)) {
		deadline = time.Now().Add(10 * time.Minute)
	}

	var tok tokenResp
	for time.Now().Before(deadline) {
		a.mu.Lock()
		if a.authCancel || !a.authFlow.Active {
			a.authCancel = false
			a.mu.Unlock()
			return
		}
		a.mu.Unlock()
		time.Sleep(interval)

		tok, err = pollToken(tokenURL, clientID, scope, grant, dc.DeviceCode, legacy)
		if err == nil {
			break
		}
		msg := err.Error()
		if strings.Contains(msg, "authorization_pending") {
			continue
		}
		if strings.Contains(msg, "slow_down") {
			interval += 3 * time.Second
			continue
		}
		a.mu.Lock()
		a.authFlow = AuthFlow{Active: false, Error: msg}
		a.mu.Unlock()
		a.authPublish()
		return
	}
	if err != nil {
		a.mu.Lock()
		a.authFlow = AuthFlow{Active: false, Error: "sign-in timed out"}
		a.mu.Unlock()
		a.authPublish()
		return
	}
	if tok.RefreshToken == "" {
		a.slog("WARN", "no refresh token returned — next launch may need re-login")
	}

	mcTok, profile, err := xboxToMinecraft(tok.AccessToken)
	if err != nil {
		a.mu.Lock()
		a.authFlow = AuthFlow{Active: false, Error: err.Error()}
		a.mu.Unlock()
		a.authPublish()
		return
	}

	acc := &Account{
		Type:      "msa",
		Name:      profile.Name,
		UUID:      dashUUID(profile.ID),
		MsRefresh: tok.RefreshToken,
		MCAccess:  mcTok.AccessToken,
		MCExpUnix: time.Now().Add(time.Duration(mcTok.ExpiresIn) * time.Second).Unix(),
		CreatedAt: time.Now().Format(time.RFC3339),
	}
	a.addAccount(acc)
	a.persistAccounts()
	a.slog("OK", "signed in as "+acc.Name+" ("+acc.UUID+")")
}

func requestDeviceCodeLegacy(url, clientID, scope string) (deviceCodeResp, error) {
	out, err := postForm(url, map[string]string{
		"client_id":      clientID,
		"scope":          scope,
		"response_type":  "device_code",
		"request":        "DR",
	})
	if err != nil {
		return deviceCodeResp{}, err
	}
	var dc deviceCodeResp
	if e := json.Unmarshal(out, &dc); e != nil {
		return deviceCodeResp{}, e
	}
	if dc.Error != "" {
		return deviceCodeResp{}, fmt.Errorf("%s: %s", dc.Error, dc.ErrorDescription)
	}
	if dc.DeviceCode == "" {
		return deviceCodeResp{}, fmt.Errorf("no device_code: %s", truncate(string(out), 200))
	}
	return dc, nil
}

func requestDeviceCodeV2(url, clientID, scope string) (deviceCodeResp, error) {
	out, err := postForm(url, map[string]string{
		"client_id": clientID,
		"scope":     scope,
	})
	if err != nil {
		// v2 returns errors as JSON with HTTP 400 — best effort parse the body
		// to surface the structured error. postForm returns the body bytes
		// inside the error string, after "HTTP <code>: ".
		var dc deviceCodeResp
		msg := err.Error()
		if idx := strings.Index(msg, ": "); idx >= 0 && idx+2 < len(msg) {
			body := msg[idx+2:]
			_ = json.Unmarshal([]byte(body), &dc)
		}
		if dc.Error != "" || dc.ErrorDescription != "" {
			return deviceCodeResp{}, fmt.Errorf("%s: %s", dc.Error, dc.ErrorDescription)
		}
		return deviceCodeResp{}, err
	}
	var dc deviceCodeResp
	if e := json.Unmarshal(out, &dc); e != nil {
		return deviceCodeResp{}, e
	}
	if dc.Error != "" {
		return deviceCodeResp{}, fmt.Errorf("%s: %s", dc.Error, dc.ErrorDescription)
	}
	return dc, nil
}

func pollToken(tokenURL, clientID, scope, grant, deviceCode string, legacy bool) (tokenResp, error) {
	form := map[string]string{
		"client_id":   clientID,
		"grant_type":  grant,
		"device_code": deviceCode,
	}
	if legacy {
		form["scope"] = scope
	}
	out, err := postForm(tokenURL, form)
	var tok tokenResp
	parseErr := json.Unmarshal(out, &tok)
	if err != nil && parseErr != nil {
		return tok, err
	}
	if tok.Error != "" {
		return tok, fmt.Errorf("%s: %s", tok.Error, tok.ErrorDesc)
	}
	if tok.AccessToken == "" {
		return tok, fmt.Errorf("no access_token: %s", truncate(string(out), 200))
	}
	return tok, nil
}

func refreshMSA(clientID string, legacy bool, refreshToken string) (tokenResp, error) {
	scope := titleAuthScope
	tokenURL := "https://login.live.com/oauth20_token.srf"
	if !legacy {
		tokenURL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
		scope = "XboxLive.signin offline_access"
	}
	out, err := postForm(tokenURL, map[string]string{
		"client_id":     clientID,
		"grant_type":    "refresh_token",
		"refresh_token": refreshToken,
		"scope":         scope,
	})
	if err != nil {
		return tokenResp{}, err
	}
	var tok tokenResp
	if e := json.Unmarshal(out, &tok); e != nil {
		return tokenResp{}, e
	}
	if tok.Error != "" {
		return tokenResp{}, fmt.Errorf("%s: %s", tok.Error, tok.ErrorDesc)
	}
	if tok.AccessToken == "" {
		return tokenResp{}, fmt.Errorf("refresh returned no token")
	}
	return tok, nil
}

// ============================== XBL -> XSTS -> MC ==============================

type xblResp struct {
	Token string `json:"Token"`
	DisplayClaims struct {
		XUI []struct {
			UHS string `json:"uhs"`
		} `json:"xui"`
	} `json:"DisplayClaims"`
}

var xblMu sync.Mutex // Xbox services dislike parallel auths per account

func xboxToMinecraft(msAccessToken string) (mcTokenResp, mcProfile, error) {
	xblMu.Lock()
	defer xblMu.Unlock()

	// 1. user token
	b1, err := postJSON("https://user.auth.xboxlive.com/user/authenticate", map[string]interface{}{
		"Properties": map[string]string{
			"AuthMethod": "RPS",
			"SiteName":   "user.auth.xboxlive.com",
			"RpsTicket":  "d=" + msAccessToken,
		},
		"RelyingParty": "http://auth.xboxlive.com",
		"TokenType":    "JWT",
	}, nil)
	if err != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xbl: %w", err)
	}
	var x1 xblResp
	if e := json.Unmarshal(b1, &x1); e != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xbl parse: %w", e)
	}
	if x1.Token == "" {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xbl: empty token")
	}

	// 2. XSTS token
	b2, xstsErr := postJSON("https://xsts.auth.xboxlive.com/xsts/authorize", map[string]interface{}{
		"Properties": map[string]interface{}{
			"SandboxId":  "RETAIL",
			"UserTokens": []string{x1.Token},
		},
		"RelyingParty": "rp://api.minecraftservices.com/",
		"TokenType":    "JWT",
	}, nil)
	if xstsErr != nil {
		var xe struct {
			XErr int64 `json:"XErr"`
		}
		if json.Unmarshal(b2, &xe) == nil {
			switch xe.XErr {
			case 2148916233:
				return mcTokenResp{}, mcProfile{}, fmt.Errorf("this Microsoft account has no Minecraft profile (never bought/created?)")
			case 2148916238:
				return mcTokenResp{}, mcProfile{}, fmt.Errorf("account is a child account")
			}
		}
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xsts: %w", xstsErr)
	}
	var x2 xblResp
	if e := json.Unmarshal(b2, &x2); e != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xsts parse: %w", e)
	}
	uhs := ""
	if len(x2.DisplayClaims.XUI) > 0 {
		uhs = x2.DisplayClaims.XUI[0].UHS
	}
	if x2.Token == "" || uhs == "" {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("xsts: missing token/uhs")
	}

	// 3. Minecraft services token
	b3, err := postJSON("https://api.minecraftservices.com/authentication/login_with_xbox",
		map[string]string{"identityToken": "XBL3.0 x=" + uhs + ";" + x2.Token}, nil)
	if err != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("mc auth: %w", err)
	}
	var mt mcTokenResp
	if e := json.Unmarshal(b3, &mt); e != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("mc auth parse: %w", e)
	}
	if mt.AccessToken == "" {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("mc auth: no access token")
	}

	// 4. profile
	b4, err := httpGetAuth("https://api.minecraftservices.com/minecraft/profile", mt.AccessToken)
	if err != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("profile: %w", err)
	}
	var prof mcProfile
	if e := json.Unmarshal(b4, &prof); e != nil {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("profile parse: %w", e)
	}
	if prof.ID == "" {
		return mcTokenResp{}, mcProfile{}, fmt.Errorf("no Minecraft profile on this account")
	}
	return mt, prof, nil
}

func httpGetAuth(url, bearer string) ([]byte, error) {
	req, err := http.NewRequest("GET", url, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("Authorization", "Bearer "+bearer)
	client := &http.Client{Timeout: 30 * time.Second}
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	b, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	if resp.StatusCode >= 400 {
		return b, fmt.Errorf("HTTP %d: %s", resp.StatusCode, truncate(string(b), 200))
	}
	return b, nil
}

type mcTokenResp struct {
	AccessToken string `json:"access_token"`
	ExpiresIn   int64  `json:"expires_in"`
}

type mcProfile struct {
	ID   string `json:"id"`
	Name string `json:"name"`
}

// ensureFreshMC returns a valid MC access token for the selected account.
func (a *App) ensureFreshMC() (*Account, string, error) {
	a.mu.Lock()
	sel := a.selected
	var acc *Account
	for _, x := range a.accounts {
		if x.UUID == sel {
			acc = x
		}
	}
	settingsCopy := a.settings
	a.mu.Unlock()
	if acc == nil {
		return nil, "", fmt.Errorf("no account selected — sign in first")
	}
	if acc.Type == "offline" {
		return acc, "0", nil
	}
	now := time.Now().Unix()
	if acc.MCAccess != "" && acc.MCExpUnix > now+120 {
		return acc, acc.MCAccess, nil
	}
	// refresh path
	clientID, legacy := a.msaClientID()
	if acc.MsRefresh == "" {
		return nil, "", fmt.Errorf("session expired — sign in again")
	}
	tok, err := refreshMSA(clientID, legacy, acc.MsRefresh)
	if err != nil {
		return nil, "", fmt.Errorf("re-login required (%v)", err)
	}
	mt, prof, err := xboxToMinecraft(tok.AccessToken)
	if err != nil {
		return nil, "", err
	}
	a.mu.Lock()
	acc.MsRefresh = tok.RefreshToken
	acc.MCAccess = mt.AccessToken
	acc.MCExpUnix = time.Now().Add(time.Duration(mt.ExpiresIn) * time.Second).Unix()
	acc.Name = prof.Name
	a.mu.Unlock()
	a.persistAccounts()
	a.slog("OK", "session refreshed for "+acc.Name)
	_ = settingsCopy
	return acc, mt.AccessToken, nil
}

// ============================== offline uuid ==============================

// offlineUUID mirrors vanilla's nameUUIDFromBytes("OfflinePlayer:"+name): MD5, v3.
func offlineUUID(name string) string {
	h := md5.Sum([]byte("OfflinePlayer:" + name))
	h[6] = h[6]&0x0F | 0x30
	h[8] = h[8]&0x3F | 0x80
	return dashUUID(fmt.Sprintf("%x", h))
}

func dashUUID(hexStr string) string {
	s := strings.ReplaceAll(hexStr, "-", "")
	if len(s) != 32 {
		return hexStr
	}
	return fmt.Sprintf("%s-%s-%s-%s-%s", s[0:8], s[8:12], s[12:16], s[16:20], s[20:32])
}
