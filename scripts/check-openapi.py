"""Verificador offline de los contratos OpenAPI 3.1 de cafe-app/api.

Uso:  pip install pyyaml jsonschema   y   python scripts/check-openapi.py api

Revisa: YAML válido, $ref resolubles, operationId únicos, respuestas 2xx, esquemas de seguridad
existentes, que los ejemplos validen contra su esquema (JSON Schema 2020-12) y que el status de
los ejemplos de Problem coincida con el código HTTP de la respuesta.
"""
import copy
import os
import sys

import jsonschema
import yaml

API_DIR = sys.argv[1]
FILES = ["common.yaml", "openapi-mobile.yaml", "openapi-admin.yaml", "openapi-bff.yaml"]
METHODS = {"get", "put", "post", "delete", "patch", "head", "options"}

docs = {f: yaml.safe_load(open(os.path.join(API_DIR, f), encoding="utf-8")) for f in FILES}
errors, codes = [], {}


def resolve(ref, current):
    file_part, _, pointer = ref.partition("#")
    target = os.path.normpath(file_part.lstrip("./")) if file_part else current
    if target not in docs:
        raise KeyError(f"archivo {target}")
    node = docs[target]
    for token in [t for t in pointer.split("/") if t]:
        token = token.replace("~1", "/").replace("~0", "~")
        node = node[token]
    return node, target


def walk_refs(node, current, path):
    if isinstance(node, dict):
        if "$ref" in node:
            try:
                resolve(node["$ref"], current)
            except (KeyError, TypeError) as e:
                errors.append(f"{current}:{path} $ref roto {node['$ref']} ({e})")
        for k, v in node.items():
            walk_refs(v, current, f"{path}/{k}")
    elif isinstance(node, list):
        for i, v in enumerate(node):
            walk_refs(v, current, f"{path}[{i}]")


def deref(node, current, depth=0):
    """Devuelve el nodo con todos los $ref expandidos (los contratos no tienen ciclos)."""
    if depth > 50:
        raise RecursionError("ciclo de $ref")
    if isinstance(node, dict):
        if "$ref" in node:
            target_node, target_file = resolve(node["$ref"], current)
            merged = deref(target_node, target_file, depth + 1)
            extra = {k: v for k, v in node.items() if k != "$ref"}
            if extra and isinstance(merged, dict):
                merged = {**merged, **deref(extra, current, depth + 1)}
            return merged
        return {k: deref(v, current, depth + 1) for k, v in node.items()}
    if isinstance(node, list):
        return [deref(v, current, depth + 1) for v in node]
    return node


def to_json_schema(schema):
    s = copy.deepcopy(schema)
    def strip(n):
        if isinstance(n, dict):
            n.pop("example", None)  # palabra de OpenAPI, no de JSON Schema
            for v in n.values():
                strip(v)
        elif isinstance(n, list):
            for v in n:
                strip(v)
    strip(s)
    return s


def validate(instance, schema, where):
    js = to_json_schema(schema)
    validator = jsonschema.Draft202012Validator(js, format_checker=jsonschema.FormatChecker())
    for err in validator.iter_errors(instance):
        errors.append(f"{where}: el ejemplo no valida → {err.message} (en {list(err.absolute_path)})")


def check_schema_examples(node, current, path):
    if isinstance(node, dict):
        if "examples" in node and isinstance(node["examples"], list) and ("type" in node or "properties" in node):
            schema = deref({k: v for k, v in node.items() if k != "examples"}, current)
            for i, ex in enumerate(node["examples"]):
                validate(ex, schema, f"{current}:{path}/examples[{i}]")
        for k, v in node.items():
            check_schema_examples(v, current, f"{path}/{k}")
    elif isinstance(node, list):
        for i, v in enumerate(node):
            check_schema_examples(v, current, f"{path}[{i}]")


def check_media(media, current, where, http_status=None):
    for ctype, m in (media or {}).items():
        if "example" in m and "schema" in m:
            schema = deref(m["schema"], current)
            validate(m["example"], schema, f"{where} [{ctype}]")
            ex = m["example"]
            if ctype == "application/problem+json" and isinstance(ex, dict):
                codes.setdefault(ex.get("code"), set()).add(f"{current}")
                if http_status and str(ex.get("status")) != str(http_status):
                    errors.append(f"{where}: status del ejemplo {ex.get('status')} ≠ {http_status}")


for fname, doc in docs.items():
    walk_refs(doc, fname, "")
if errors:
    print("REFS ROTOS:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

for fname, doc in docs.items():
    if doc.get("openapi") != "3.1.0":
        errors.append(f"{fname}: openapi debe ser 3.1.0")
    check_schema_examples(doc.get("components", {}).get("schemas", {}), fname, "#/components/schemas")

    schemes = set(doc.get("components", {}).get("securitySchemes", {}).keys())
    def check_security(reqs, where):
        for req in reqs or []:
            for name in req:
                if name not in schemes:
                    errors.append(f"{where}: esquema de seguridad inexistente {name}")
    check_security(doc.get("security"), f"{fname}:security")

    for rname, resp in doc.get("components", {}).get("responses", {}).items():
        check_media(resp.get("content"), fname, f"{fname}:responses/{rname}")

    op_ids = set()
    for p, item in (doc.get("paths") or {}).items():
        for method, op in item.items():
            if method not in METHODS:
                continue
            where = f"{fname}:{method.upper()} {p}"
            oid = op.get("operationId")
            if not oid:
                errors.append(f"{where}: falta operationId")
            elif oid in op_ids:
                errors.append(f"{where}: operationId repetido {oid}")
            op_ids.add(oid)
            if not any(str(c).startswith("2") for c in op.get("responses", {})):
                errors.append(f"{where}: sin respuesta 2xx")
            check_security(op.get("security"), where)
            rb = op.get("requestBody")
            if rb:
                rb = deref(rb, fname)
                check_media(rb.get("content"), fname, f"{where} requestBody")
            for status, resp in op.get("responses", {}).items():
                resp_node = deref(resp, fname)
                if "$ref" in resp:
                    ref_resp, ref_file = resolve(resp["$ref"], fname)
                    check_media(ref_resp.get("content"), ref_file, f"{where} {status}", status)
                else:
                    check_media(resp_node.get("content"), fname, f"{where} {status}", status)
        for prm in item.get("parameters", []):
            prm_d = deref(prm, fname)
            if "example" in prm_d and "schema" in prm_d:
                validate(prm_d["example"], prm_d["schema"], f"{fname}:{p} parámetro {prm_d['name']}")
    if fname != "common.yaml":
        print(f"{fname}: {len(op_ids)} operaciones")

print("\nCódigos de error usados en ejemplos:", ", ".join(sorted(c for c in codes if c)))
if errors:
    print(f"\n{len(errors)} PROBLEMAS:")
    for e in errors:
        print(" -", e)
    sys.exit(1)
print("\nOK: refs, operationIds, seguridad y ejemplos válidos.")
