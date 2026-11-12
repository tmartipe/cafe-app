"""Verifica el versionado de los contratos en un PR (api/README.md → "Versionado", SCRUM-20).

Compara los contratos de la base y del PR **ya unidos con `redocly bundle`**, así un cambio en
common.yaml cuenta como cambio de cada contrato que lo usa. Para cada archivo:

- Si el contenido cambió (sin contar `info.version`), `info.version` tiene que ser mayor.
- Un salto de MAJOR no se permite en un contrato existente: va en un archivo nuevo (/v2).
- Toda versión nueva necesita su entrada `### <versión>` en la sección `## <archivo>` de CHANGELOG.md.
- No se puede borrar un contrato existente.

Uso:
  python scripts/check-contract-versions.py --base build/api/base --head build/api/head --changelog api/CHANGELOG.md
"""
import argparse
import copy
import re
import sys
from pathlib import Path

import yaml

SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def load(path: Path):
    with path.open(encoding="utf-8") as f:
        return yaml.safe_load(f)


def version_of(doc, name):
    raw = str((doc.get("info") or {}).get("version", ""))
    m = SEMVER.match(raw)
    if not m:
        raise ValueError(f"{name}: info.version '{raw}' no es semver MAJOR.MINOR.PATCH")
    return tuple(int(x) for x in m.groups()), raw


def without_version(doc):
    d = copy.deepcopy(doc)
    d.get("info", {}).pop("version", None)
    return d


def changelog_versions(text: str) -> dict:
    """{archivo: {versiones}} a partir de '## archivo' y '### versión — fecha'."""
    result, current = {}, None
    for line in text.splitlines():
        h2 = re.match(r"^##\s+`?([\w.-]+\.ya?ml)`?\s*$", line)
        if h2:
            current = h2.group(1)
            result.setdefault(current, set())
            continue
        if line.startswith("## "):
            current = None
            continue
        h3 = re.match(r"^###\s+(\d+\.\d+\.\d+)\b", line)
        if h3 and current:
            result[current].add(h3.group(1))
    return result


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True, type=Path)
    ap.add_argument("--head", required=True, type=Path)
    ap.add_argument("--changelog", required=True, type=Path)
    args = ap.parse_args()

    entries = changelog_versions(args.changelog.read_text(encoding="utf-8"))
    head_files = {p.name: p for p in sorted(args.head.glob("*.yaml"))}
    base_files = {p.name: p for p in sorted(args.base.glob("*.yaml"))} if args.base.exists() else {}
    errors, report = [], []

    for name in sorted(set(base_files) - set(head_files)):
        errors.append(f"{name}: se borró un contrato existente; eso rompe a los clientes. Marcá las operaciones como deprecated en lugar de borrarlo.")

    for name, head_path in head_files.items():
        head = load(head_path)
        try:
            hv, hv_raw = version_of(head, name)
        except ValueError as e:
            errors.append(str(e))
            continue

        needs_entry = False
        if name not in base_files:
            report.append(f"{name}: contrato nuevo, versión {hv_raw}")
            needs_entry = True
        else:
            base = load(base_files[name])
            try:
                bv, bv_raw = version_of(base, name)
            except ValueError:
                bv, bv_raw = (0, 0, 0), "?"
            changed = without_version(base) != without_version(head)
            if not changed:
                report.append(f"{name}: sin cambios ({hv_raw})")
                if hv != bv:
                    errors.append(f"{name}: cambió info.version ({bv_raw} → {hv_raw}) pero no el contrato.")
                continue
            if hv <= bv:
                errors.append(f"{name}: el contrato cambió pero info.version sigue en {hv_raw} (base {bv_raw}). Subí MINOR si el cambio es aditivo o PATCH si es solo documentación.")
                continue
            if hv[0] > bv[0]:
                errors.append(f"{name}: salto de MAJOR ({bv_raw} → {hv_raw}) en un contrato existente. Un cambio incompatible va en un archivo nuevo con su ruta /v{hv[0]}.")
                continue
            report.append(f"{name}: {bv_raw} → {hv_raw}")
            needs_entry = True

        if needs_entry and hv_raw not in entries.get(name, set()):
            errors.append(f"{name}: falta la entrada '### {hv_raw}' en la sección '## {name}' de {args.changelog}.")

    for line in report:
        print(line)
    if errors:
        print(f"\n{len(errors)} problema(s) de versionado:")
        for e in errors:
            print(f" - {e}")
            print(f"::error::{e}")
        return 1
    print("\nVersionado OK.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
