#!/usr/bin/env python3
"""Compare the 25 /api declarations offline. Run smoke-api.py separately for real HTTP.

The source checks cover this project's Retrofit and Spring annotation conventions.
Unrecognized signatures or new operations require reviewing the mappings here.
"""
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android/app/src/main/java/com/yingjian/feiyi/data"
SERVER = ROOT / "server/src/main/java/com/yingjian/api"
PNG = "image/png"


def check(condition, message):
    if not condition:
        raise SystemExit(message)


def register(results, key, **fields):
    check(key not in results, f"Duplicate operation {key}")
    results[key] = fields


def json_body(args):
    match = re.search(r"@(?:RequestBody|Body)\s+(\w+)", args)
    if not match:
        return None
    # The partial preferences body is serialized with null fields omitted on
    # Android and validated field by field from a JsonNode on the server.
    aliases = {"InterestRequest": "InterestRecommendationInput", "Input": "InterestRecommendationInput",
               "Preferences": "PreferencesPatch", "JsonNode": "PreferencesPatch"}
    return aliases.get(match[1], match[1])


def envelope(key, reply):
    if reply.startswith("ResponseEntity<"):
        reply = reply[len("ResponseEntity<"):-1]
    match = re.fullmatch(r"Envelope<(.+)>", reply)
    check(match, f"Expected a JSON envelope for {key}")
    model = match[1]
    model = re.sub(r"\bWork\b", "WorkCard", model).replace("CraftWorkCard", "CraftWork")
    if model == "List<CraftWork>":
        return "EnvelopeCraftWorkList"
    if key == ("GET", "/api/me/heritage-personality") and model == "PersonalityResult":
        return "EnvelopeOptionalPersonalityResult"
    return "Envelope" + model.replace("<", "").replace(">", "")


def android():
    source = (ANDROID / "FeiyiApi.java").read_text(encoding="utf-8")
    repo = (ANDROID / "Repository.java").read_text(encoding="utf-8")
    pattern = (r'(@Multipart\s+)?@([A-Z]+)\("([^"]+)"\)\s+(@Streaming\s+)?'
               r'Call<(\S+)>\s+\w+\((.*?)\);')
    results = {}
    for multipart, method, path, streaming, reply, args in re.findall(pattern, source, re.S):
        key = method, "/" + path
        body = json_body(args)
        if multipart:
            parts = re.findall(r'@Part\("(\w+)"\)', args)
            # The file part name is set by Repository rather than @Part.
            files = re.findall(r'MultipartBody\.Part\.createFormData\(\s*"(\w+)"', repo)
            check("@Part MultipartBody.Part" in args and len(files) == 1 and '"image/png"' in repo,
                  f"Expected a PNG upload for {key}")
            body = sorted(parts + files)
        if reply == "ResponseBody":
            check(streaming, f"Missing @Streaming on {key}")
            response = PNG
        else:
            response = envelope(key, reply)
        register(results, key, auth='@Header("Authorization")' in args,
                 query=sorted(re.findall(r'@Query\("(\w+)"\)', args)),
                 path=sorted(re.findall(r'@Path\("(\w+)"\)', args)),
                 body=body, response=response)
    return results


def status_codes(args, code):
    # Craft uploads return 201 on creation and 200 for an existing clientId.
    if "ResponseEntity.status(" in code:
        status = re.search(r"ResponseEntity\.status\((.*?)\)\s*\.body", code, re.S)
        check(status, "Review dynamic response status")
        codes = {"CREATED": "201", "OK": "200"}
        return sorted(codes[k] for k in re.findall(r"HttpStatus\.(\w+)", status[1]))
    return ["201" if "@ResponseStatus(HttpStatus.CREATED)" in args else "200"]


def spring():
    results = {}
    security = (SERVER / "security/SecurityConfig.java").read_text(encoding="utf-8")
    rules = re.findall(r'\.requestMatchers\(HttpMethod\.(\w+),([^)]+)\)\.permitAll\(\)', security)
    public = {(m, p) for m, paths in rules for p in re.findall(r'"(/api/[^"]+)"', paths)}
    check('.anyRequest().hasAuthority("SCOPE_member")' in security, "Review Spring default authorization")
    for file in (SERVER / "controller").glob("*Controller.java"):
        source = file.read_text(encoding="utf-8")
        base = re.search(r'@RequestMapping\("([^"]+)"\)', source)
        protected = '@SecurityRequirement(name = "bearerAuth")' in source.split("public class")[0]
        handlers = re.split(r'@(Get|Post|Put|Patch|Delete)Mapping\b', source)
        for method, handler in zip(handlers[1::2], handlers[2::2]):
            args, code = re.split(r"\)\s*\{", handler, maxsplit=1)
            suffix = re.match(r'\("([^"]+)"\)', args)
            key = method.upper(), (base[1] if base else "") + (suffix[1] if suffix else "")
            auth = protected or '@SecurityRequirement(name = "bearerAuth")' in args
            public_key = key[0], re.sub(r"\{\w+\}", "*", key[1])
            check(auth == (public_key not in public), f"Spring authorization mismatch for {key}")
            signature = re.search(r"(Envelope<\S+>|ResponseEntity<\S+>)\s+(\w+)\(", args)
            check(signature, f"Unsupported Spring handler {key}")
            operation = re.search(r'@Operation\(\s*operationId\s*=\s*"(\w+)"', args)
            body = json_body(args)
            if "MediaType.MULTIPART_FORM_DATA_VALUE" in args:
                body = sorted(re.findall(r'@Request(?:Param|Part)\("(\w+)"\)', args))
                check('@RequestPart("image") MultipartFile' in args, f"Missing file parameter for {key}")
            if signature[1] == "ResponseEntity<Resource>":
                check(".contentType(MediaType.IMAGE_PNG)" in code, f"Expected PNG for {key}")
                response = PNG
            else:
                response = envelope(key, signature[1])
            register(results, key, operation_id=operation[1] if operation else signature[2],
                     auth=auth, query=sorted(re.findall(r"@RequestParam\(required = false\) \w+ (\w+)", args)),
                     path=sorted(re.findall(r"@PathVariable \w+ (\w+)", args)),
                     body=body, response=response, statuses=status_codes(args, code),
                     total='setHeader("X-Total-Count"' in code)
    return results


def payload(message):
    (mime, entry), = message["content"].items()
    schema = entry["schema"]
    if mime == PNG:
        check(schema.get("format") == "binary" and schema.get("contentMediaType") == PNG, "Expected raw PNG data")
        return PNG
    if mime == "multipart/form-data":
        fields = schema["properties"]
        check(set(fields) == set(schema["required"]), "All craft upload parts must be required")
        check(fields["image"].get("contentMediaType") == PNG and fields["image"].get("format") == "binary",
              "Expected a binary PNG in upload schema")
        return sorted(fields)
    check(mime == "application/json" and "$ref" in schema, f"Expected a JSON schema reference, got {mime}")
    return schema["$ref"].split("/")[-1]


def documented(spec):
    results = {}
    for path, methods in spec["paths"].items():
        for method, op in methods.items():
            if op.get("x-implementation-status") == "planned":
                continue
            key = method.upper(), path
            request = op.get("requestBody")
            check(not request or request.get("required"), f"Expected a required request body for {key}")
            success = {s: r for s, r in op["responses"].items() if s.startswith("2")}
            responses = {payload(r) for r in success.values()}
            check(len(responses) == 1, f"Review success responses for {key}")
            reply = next(iter(success.values()))
            params = op.get("parameters", [])
            for p in params:
                check(p.get("required", False) == (p["in"] == "path"), f"Parameter requirement changed for {key}")
            security = op.get("security", spec.get("security", []))
            check(security in ([], [{"bearerAuth": []}]), f"Unexpected security scheme for {key}")
            register(results, key, operation_id=op["operationId"], auth=bool(security),
                     query=sorted(p["name"] for p in params if p["in"] == "query"),
                     path=sorted(p["name"] for p in params if p["in"] == "path"),
                     constraints={p["name"]: p["schema"] for p in params},
                     body=payload(request) if request else None, response=responses.pop(),
                     multipart=request["content"].get("multipart/form-data") if request else None,
                     statuses=sorted(success), total="X-Total-Count" in reply.get("headers", {}))
    check(len({v["operation_id"] for v in results.values()}) == len(results), "Duplicate operationId")
    for section, key in re.findall(r'"\$ref":\s*"#/components/(\w+)/(\w+)"', json.dumps(spec)):
        check(key in spec["components"][section], f"Unresolved OpenAPI reference: {section}/{key}")
    return results


def main():
    snapshot, contract = (json.loads((ROOT / "docs" / name).read_text(encoding="utf-8"))
                          for name in ("openapi.json", "openapi-contract.json"))
    expected = documented(contract)
    check(len(expected) == 25, "Expected 25 implemented operations. Review contract scope.")
    guide = (ROOT / "docs" / "接口文档.md").read_text(encoding="utf-8")
    documented_paths = re.findall(r"^\| 已实现 \| `([A-Z]+) (/api/[^`]+)`", guide, re.M)
    check(sorted(documented_paths) == sorted(expected), "Check the implemented /api routes in docs/接口文档.md")
    for name, actual in [("Android", android()), ("Spring", spring()), ("OpenAPI snapshot", documented(snapshot))]:
        changed = actual.keys() ^ expected.keys()
        check(not changed, f"{name} route mismatch: {sorted(changed)}")
        for key, fields in actual.items():
            for field, value in fields.items():
                wanted = expected[key][field]
                check(value == wanted, f"{name} {key} {field}: {value} != {wanted}")
    for section in ("schemas", "headers", "securitySchemes"):
        for key, current in snapshot["components"][section].items():
            # Keep the snapshot's historical component names as aliases.
            if key not in contract["components"][section] and "$ref" in current:
                continue
            check(current == contract["components"][section].get(key), f"OpenAPI mismatch: {section}/{key}")
    print("OK: 25 operations match across Retrofit, Spring MVC and both OpenAPI files.")


if __name__ == "__main__":
    main()
