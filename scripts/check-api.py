#!/usr/bin/env python3
"""Offline check for the project's Retrofit, Spring MVC and OpenAPI declarations."""
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android/app/src/main/java/com/yingjian/feiyi/data"
SERVER = ROOT / "server/src/main/java/com/yingjian/api/controller"


def envelope(model):
    model = re.sub(r"\bWork\b", "WorkCard", model)
    return "Envelope" + model.replace("<", "").replace(">", "")


def register(operations, key, **fields):
    if key in operations:
        raise ValueError(f"Duplicate operation {key}")
    operations[key] = fields


def android():
    source = (ANDROID / "FeiyiApi.java").read_text(encoding="utf-8")
    pattern = r'@([A-Z]+)\("([^"]+)"\)\s+Call<Envelope<(\S+)>>\s+\w+\((.*?)\);'
    results = {}
    for method, path, reply, args in re.findall(pattern, source, re.S):
        body = re.search(r"@Body\s+(\w+)", args)
        register(results, (method, "/" + path),
                 auth='@Header("Authorization")' in args,
                 query=sorted(re.findall(r'@Query\("(\w+)"\)', args)),
                 path=sorted(re.findall(r'@Path\("(\w+)"\)', args)),
                 body=body[1] if body else None, response=envelope(reply))
    return results


def spring():
    results = {}
    for file in SERVER.glob("*Controller.java"):
        source = file.read_text(encoding="utf-8")
        base = re.search(r'@RequestMapping\("([^"]+)"\)', source)[1]
        protected = '@SecurityRequirement(name = "bearerAuth")' in source.split("public class")[0]
        # Project controllers use class-level paths and one mapping per handler.
        handlers = re.split(r'@(Get|Post|Put|Patch|Delete)Mapping(?:\("([^"]*)"\))?', source)
        for method, suffix, handler in zip(handlers[1::3], handlers[2::3], handlers[3::3]):
            args = re.split(r"\)\s*\{", handler, maxsplit=1)[0]
            signature = re.search(r"Envelope<(\S+)>\s+(\w+)\(", args)
            operation = re.search(r'@Operation\(operationId = "(\w+)"', args)
            body = re.search(r"@RequestBody\s+(\w+)", args)
            request = body[1] if body else None
            if request == "Input":
                request = re.search(r'@Schema\(name = "(\w+)"\)\s+public record Input', source)[1]
            register(results, (method.upper(), base + (suffix or "")),
                     operation_id=operation[1] if operation else signature[2],
                     auth=protected,
                     query=sorted(re.findall(r"@RequestParam\(required = false\) \w+ (\w+)", args)),
                     path=sorted(re.findall(r"@PathVariable \w+ (\w+)", args)),
                     body=request, response=envelope(signature[1]),
                     status="201" if "@ResponseStatus(HttpStatus.CREATED)" in args else "200",
                     total='setHeader("X-Total-Count"' in handler)
    return results


def schema(message):
    media = message["content"]
    entry = media.get("application/json") or media["*/*"]
    return entry["schema"]["$ref"].split("/")[-1]


def documented(spec):
    results = {}
    for path, methods in spec["paths"].items():
        for method, op in methods.items():
            if op.get("x-implementation-status") == "planned":
                continue
            status, = [s for s in op["responses"] if s.startswith("2")]
            reply = op["responses"][status]
            params = op.get("parameters", [])
            register(results, (method.upper(), path),
                     operation_id=op["operationId"],
                     constraints={p["name"]: p["schema"] for p in params},
                     auth={"bearerAuth": []} in op.get("security", []),
                     query=sorted(p["name"] for p in params if p["in"] == "query" and not p.get("required")),
                     path=sorted(p["name"] for p in params if p["in"] == "path" and p["required"]),
                     body=schema(op["requestBody"]) if "requestBody" in op else None,
                     response=schema(reply), status=status, total="X-Total-Count" in reply.get("headers", {}))
    return results


def main():
    snapshot, contract = (json.loads((ROOT / "docs" / name).read_text(encoding="utf-8"))
                          for name in ("openapi.json", "openapi-contract.json"))
    expected = documented(contract)
    extensions = sum(path.startswith("/api/me/favorites") for _, path in expected)
    if (len(expected) - extensions, extensions) != (11, 3):
        raise SystemExit("Expected 11 core and 3 favorites operations. Review contract scope.")
    for name, actual in [("Android", android()), ("Spring", spring()), ("OpenAPI snapshot", documented(snapshot))]:
        changed = actual.keys() ^ expected.keys()
        if changed:
            raise SystemExit(f"{name} route mismatch: {sorted(changed)}")
        for key, fields in actual.items():
            for field, value in fields.items():
                if value != expected[key][field]:
                    raise SystemExit(f"{name} {key} {field}: {value} != {expected[key][field]}")
    for key, current in snapshot["components"]["schemas"].items():
        full = contract["components"]["schemas"][key]
        implemented = {k: v for k, v in full["properties"].items()
                       if v.get("x-implementation-status") != "planned"}
        if current != dict(full, properties=implemented):
            raise SystemExit(f"OpenAPI schema mismatch: {key}")
    print("OK: 11 core + 3 favorites operations match across Retrofit, Spring MVC and both OpenAPI files.")


if __name__ == "__main__":
    main()
