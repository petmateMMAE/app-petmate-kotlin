#!/usr/bin/env bash
# Prueba que la puerta de calidad del pipeline de verdad reprueba (001/T-030, C-17).
#
# Una puerta que nadie ha visto ponerse en rojo no demuestra nada. Esto extrae el script del paso
# "Resumen etapa -> resultado" del propio pipeline.yml (no una copia, que se podria desfasar), lo
# ejecuta con resultados inventados y comprueba que el codigo de salida es el que debe ser.
# Si alguien cambia una etapa de bloqueante a informativa, o rompe el script, falla aqui.
set -euo pipefail

workflow="${1:-.github/workflows/pipeline.yml}"
py="$(command -v python3 || command -v python)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

"$py" - "$workflow" "$work/gate.sh" <<'PY'
import re, sys
lines = open(sys.argv[1], encoding="utf-8").read().replace("\r\n", "\n").split("\n")
start = next(i for i, l in enumerate(lines) if "name: Resumen etapa -> resultado" in l)
run = next(i for i in range(start, len(lines)) if lines[i].strip() == "run: |")
indent = len(lines[run]) - len(lines[run].lstrip())
body = []
for l in lines[run + 1:]:
    if l.strip() and len(l) - len(l.lstrip()) <= indent:
        break
    body.append(l)
base = min(len(l) - len(l.lstrip()) for l in body if l.strip())
open(sys.argv[2], "w", encoding="utf-8", newline="\n").write(
    "\n".join(l[base:] if l.strip() else "" for l in body) + "\n")
# Los jobs de `needs` de quality-gate: cada uno tiene que tener su R_* en el script.
gate = next(i for i, l in enumerate(lines) if re.match(r"  quality-gate:", l))
needs = []
i = next(i for i in range(gate, len(lines)) if lines[i].strip() == "needs:") + 1
while lines[i].strip().startswith("- "):
    needs.append(lines[i].strip()[2:]); i += 1
open(sys.argv[2] + ".needs", "w", newline="\n").write("\n".join(needs) + "\n")
PY

fail=0
check() { # descripcion salida_esperada VAR=valor...
  local desc="$1" want="$2"; shift 2
  local got=0
  env R_SECRETS=success R_BUILD=success R_SAST=success R_MOBILE=success R_DEPENDENCIES=success \
      R_MATRIX=success R_FEATURES=success R_COVERAGE=success R_STYLE=success "$@" \
      GITHUB_STEP_SUMMARY="$work/summary.md" bash "$work/gate.sh" >/dev/null 2>&1 || got=$?
  if [ "$got" -ne "$want" ]; then
    echo "::error::Puerta de calidad: '$desc' deberia salir con $want y salio con $got."
    fail=1
  fi
}

check "todo en verde pasa" 0
check "las pruebas fallan -> rojo" 1 R_FEATURES=failure
check "estilo falla -> rojo" 1 R_STYLE=failure
check "gitleaks falla -> rojo" 1 R_SECRETS=failure
# Una etapa bloqueante omitida NO cuenta como correcta: si no, un job saltado deja pasar el cambio.
check "una etapa bloqueante omitida -> rojo" 1 R_BUILD=skipped
# CodeQL esta declarada informativa: su fallo no debe bloquear (decision registrada en 001/T-029).
check "CodeQL (informativa) falla -> sigue en verde" 0 R_SAST=failure

# Cada job de `needs` debe estar en el script; si no, la puerta no lo juzga y su fallo pasa en silencio.
while IFS= read -r job; do
  [ -n "$job" ] || continue
  if ! grep -q "needs\.${job}\.result" "$workflow" ; then
    echo "::error::El job '$job' esta en needs de la puerta pero su resultado no se lee."
    fail=1
  fi
done < "$work/gate.sh.needs"

if [ "$fail" -ne 0 ]; then exit 1; fi
echo "La puerta de calidad reprueba cuando debe y deja pasar cuando debe."
