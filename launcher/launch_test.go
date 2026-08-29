package main

import "testing"

func TestNormalizeServerAddr(t *testing.T) {
	tests := []struct {
		name string
		in   string
		want string
	}{
		{"blank", "", ""},
		{"hostname", " play.example.test ", "play.example.test"},
		{"ipv4", "127.0.0.1:25565", "127.0.0.1:25565"},
		{"ipv6", "[::1]:25565", "[::1]:25565"},
	}
	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			got, err := normalizeServerAddr(tc.in)
			if err != nil {
				t.Fatalf("normalizeServerAddr(%q): %v", tc.in, err)
			}
			if got != tc.want {
				t.Fatalf("normalizeServerAddr(%q) = %q, want %q", tc.in, got, tc.want)
			}
		})
	}
}

func TestNormalizeServerAddrRejectsInvalidInput(t *testing.T) {
	for _, input := range []string{
		"https://play.example.test",
		"play.example.test:0",
		"play.example.test:65536",
		"play.example.test:not-a-port",
		"::1",
		"play.example.test:25565/extra",
	} {
		if _, err := normalizeServerAddr(input); err == nil {
			t.Fatalf("normalizeServerAddr(%q) accepted invalid input", input)
		}
	}
}
