"""Recorre los pasos del job `seguridad` de ci.yml con la regla de GitHub para `if`: sin `if` es success();
`!cancelled()` corre aunque un paso anterior haya fallado. Ejecuta los `run:`; las acciones `uses:` solo se anotan."""
import os, subprocess, sys, yaml
repo, sin_guarda = sys.argv[1], "--sin-guarda" in sys.argv
pasos = yaml.safe_load(open(f"{repo}/.github/workflows/ci.yml"))["jobs"]["seguridad"]["steps"]
fallo = False
sha = subprocess.check_output(["git", "-C", repo, "rev-parse", "HEAD"], text=True).strip()
for p in pasos:
    nombre = p.get("name") or p.get("uses")
    cond = str(p.get("if", "")).replace("${{", "").replace("}}", "").strip()
    if sin_guarda and cond == "!cancelled()":
        cond = ""
    if cond == "!cancelled()":
        corre = True
    elif cond == "github.event_name == 'workflow_dispatch'":
        corre = not fallo
    elif cond == "github.event_name != 'workflow_dispatch'" or cond.startswith("startsWith(github.head_ref"):
        corre = False
    elif cond == "":
        corre = not fallo
    else:
        sys.exit(f"condicion no contemplada: {cond}")
    if not corre:
        print(f"SALTADO   {nombre}", flush=True); continue
    if "run" not in p:
        print(f"accion    {nombre} (no se ejecuta en local)", flush=True); continue
    r = subprocess.run(["bash", "-eo", "pipefail", "-c", p["run"]], cwd=repo, env={**os.environ, "GITHUB_SHA": sha},
                       capture_output=True, text=True)
    print(f"{'OK' if r.returncode == 0 else 'ROJO'}({r.returncode})  {nombre}", flush=True)
    print("\n".join("    " + l for l in (r.stdout + r.stderr).strip().splitlines()[-6:]), flush=True)
    fallo = fallo or r.returncode != 0
print(f"trabajo: {'ROJO' if fallo else 'VERDE'}")
