#!/usr/bin/env python3
"""
qa/gate_all.py — unified §5 pipeline gate (Layers 1-3) for Voidfall Client.
Runs in order: qa_check (77/77) -> validate_pack -> contrast_audit -> parse_spark -> gradlew test
Exits 0 = ALL PASS, 1 = ANY FAIL. Used as §5 hard gate per OPENCODE.md + ROADMAP_STATUS P8/Phase2.

Usage:
  python qa/gate_all.py            # full gate (needs python + gradle wrapper present)
  python qa/gate_all.py --no-build # skip gradlew steps (pure python QA only, no Java toolchain)
  python qa/gate_all.py --verbose
"""
import subprocess, sys, pathlib, os, argparse

ROOT = pathlib.Path(__file__).resolve().parent.parent
PASS = 0; FAIL = 1

def run(cmd, cwd=ROOT, check=True):
    label = " ".join(cmd) if isinstance(cmd, list) else cmd
    print(f"\n=== {label} ===", flush=True)
    try:
        result = subprocess.run(cmd, cwd=str(cwd), shell=isinstance(cmd, str),
                                capture_output=False, text=True)
        ok = result.returncode == 0
    except Exception as e:
        print(f"[gate_all] launch failed for {label}: {e}")
        return False
    print(f"[gate_all] {label} -> {'PASS' if ok else 'FAIL'} (exit {result.returncode})", flush=True)
    return ok

def main():
    ap = argparse.ArgumentParser(description="Voidfall §5 unified gate")
    ap.add_argument("--no-build", action="store_true", help="skip gradlew build/test (python-only layers 1+3 partial)")
    ap.add_argument("--verbose", action="store_true")
    args = ap.parse_args()

    results = []
    # Layer 1 — unit / pack / contrast (no Minecraft needed).
    # The python gates live in scripts/ (qa_check, validate_pack,
    # contrast_audit); gate_all.py itself lives in qa/.
    results.append(("L1 qa_check (77/77)", run([sys.executable, str(ROOT / "scripts" / "qa_check.py")])))
    results.append(("L1 validate_pack (pack_format 34)", run([sys.executable, str(ROOT / "scripts" / "validate_pack.py")])))
    results.append(("L1 contrast_audit (L16 black-lock)", run([sys.executable, str(ROOT / "scripts" / "contrast_audit.py")])))
    # Layer 3 partial — Spark budget gate (harness PASS without live log, hard FAIL on live over-budget)
    results.append(("L3 parse_spark (HUD 1.5ms/BD 0.8ms)", run([sys.executable, str(ROOT / "qa" / "parse_spark.py")])))

    if not args.no_build:
        # Layer 2 + Layer 3 build — use wrapper with OS-appropriate name
        gradlew = "gradlew.bat" if os.name == "nt" else "./gradlew"
        # Use absolute wrapper path on Windows to avoid PATH ambiguity
        gw_path = ROOT / gradlew
        if gw_path.exists() or os.name != "nt":
            gw_cmd = [str(gw_path), "test", "--rerun-tasks"] if os.name == "nt" else ["./gradlew", "test", "--rerun-tasks"]
            results.append(("L2 gradlew test (JUnit 30/30)", run(gw_cmd)))
        else:
            print(f"[gate_all] WARN gradlew not found at {gw_path} — skipping build layer")
            results.append(("L2 gradlew test", False))
    else:
        print("\n[gate_all] --no-build: skipping gradlew test/build layers", flush=True)

    print("\n" + "="*56, flush=True)
    print("GATE_ALL SUMMARY (§5 Layers 1-3):", flush=True)
    for name, ok in results:
        print(f"  {'PASS' if ok else 'FAIL'}  {name}", flush=True)
    all_pass = all(ok for _, ok in results)
    print(f"\n{'ALL PASS — §5 GATE GREEN (b45+)' if all_pass else 'GATE FAIL — fix FAILED layers'}", flush=True)
    print("  harness: qa/parse_spark.py + qa_check 77/77 + validate_pack + contrast_audit + JUnit", flush=True)
    print("  live Xvfb Spark p95 / Mineflayer soak / clip capture still pending game run per BACKLOG 7-9\n", flush=True)
    sys.exit(PASS if all_pass else FAIL)

if __name__ == "__main__":
    main()
