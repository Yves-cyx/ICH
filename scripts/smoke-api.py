#!/usr/bin/env python3
"""Exercise the deployed service with real HTTP requests and isolated accounts."""
import json
import os
import urllib.error
import urllib.parse
import urllib.request
import uuid

base = os.environ.get("API_BASE", "http://127.0.0.1:8096").rstrip("/")


def request_api(method, path, body=None, token=None, status=200):
    headers = {}
    if body is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(
        base + path, json.dumps(body).encode() if body is not None else None,
        headers, method=method
    )
    try:
        reply = urllib.request.urlopen(request, timeout=8)
    except urllib.error.HTTPError as error:
        reply = error
    with reply:
        result = json.load(reply)
        assert reply.status == status, (path, reply.status, result)
        return result, reply.headers


def call(method, path, body=None, token=None, status=200):
    return request_api(method, path, body, token, status)[0]


def query(path, **parameters):
    return path + "?" + urllib.parse.urlencode(parameters)


def ids(entries):
    return [entry["id"] for entry in entries]


def register():
    username = "test_" + uuid.uuid4().hex[:10]
    password = "TestPass456!"
    account = {"username": username, "password": password}
    token = call("POST", "/api/auth/register", account, status=201)["data"]["token"]
    assert call("POST", "/api/auth/login", account)["data"]["token"]
    return token, username, password


api_paths = call("GET", "/v3/api-docs")["paths"]
assert "/api/works/{id}" in api_paths
chat = "/api/ai/chat"
assert {"bearerAuth": []} in api_paths[chat]["post"]["security"]
call("POST", chat, {}, status=401)
recommend = "/api/ai/interest-recommendation"
assert {"bearerAuth": []} in api_paths[recommend]["post"]["security"]
call("POST", recommend, {}, status=401)
for endpoint in ("/api/heritage", "/api/me/favorites", "/api/craft-works"):
    assert "X-Total-Count" in api_paths[endpoint]["get"]["responses"]["200"]["headers"]
assert {"put", "delete"} <= api_paths["/api/me/favorites/{heritageId}"].keys()
entries = call("GET", "/api/heritage")["data"]
assert len(entries) >= 59, len(entries)
assert call("GET", "/api/heritage/" + str(entries[0]["id"]))["data"]["description"]
by_id = {entry["id"]: entry for entry in entries}
assert by_id[1]["features"] and by_id[1]["background"]
assert any(e["type"] == "stage" for e in by_id[1]["experiences"])
assert any(e["type"] == "viewer" and e["assetId"] == "shadow-figure" for e in by_id[1]["experiences"])
for entry_id, kind, asset in (
    (3, "drawing", "paper_cut"),
    (5, "viewer", "kangxi-blue-white-vase"),
    (6, "viewer", "met-prince-lu-guqin"),
    (25, "viewer", "fitzwilliam-cloisonne-censer"),
    (57, "drawing", "tie_dye"),
    (58, "drawing", "wood_type"),
    (59, "viewer", "qianlong-carved-lacquer-box"),
):
    detail = call("GET", f"/api/heritage/{entry_id}")["data"]
    link = {"type": kind, "assetId": asset}
    assert link in by_id[entry_id]["experiences"] and link in detail["experiences"], (entry_id, asset)
assert by_id[59]["artKey"] == "carved_lacquer" and by_id[59].get("coverUrl") is None
for heritage_id in range(1, 60):
    sources = by_id[heritage_id]["sources"]
    assert sources and all(s["url"].startswith("https://") and s["title"] for s in sources), heritage_id
cover_url = by_id[7]["coverUrl"]
assert cover_url and cover_url.startswith("/images/heritage/"), cover_url
with urllib.request.urlopen(urllib.parse.urljoin(base + "/", cover_url), timeout=8) as cover:
    assert cover.status == 200 and cover.headers.get_content_type() == "image/jpeg"
    assert cover.read().startswith(b"\xff\xd8\xff")
call("GET", "/images/heritage/does-not-exist.jpg", status=404)

# 搜索覆盖三个字段，分页须保留原有数组结构。
for keyword in ("  皮影戏  ", "华县", "一盏灯"):
    result = call("GET", query("/api/heritage", keyword=keyword, category="表演"))
    assert ids(result["data"]) == [1], (keyword, result)
assert call("GET", query("/api/heritage", keyword="华县", category="工艺"))["data"] == []
for wildcard in ("%", "_", "!"):
    expected = [item["id"] for item in entries if any(wildcard in item[key] for key in ("title", "region", "summary"))]
    assert ids(call("GET", query("/api/heritage", keyword=wildcard))["data"]) == expected
assert ids(call("GET", query("/api/heritage", keyword="  "))["data"]) == ids(entries)
page, headers = request_api("GET", query("/api/heritage", category="工艺", page=2, size=1))
crafts = [entry["id"] for entry in entries if entry["category"] == "工艺"]
assert ids(page["data"]) == crafts[1:2]
assert int(headers["X-Total-Count"]) == len(crafts)
page, headers = request_api("GET", query("/api/heritage", size=1))
assert ids(page["data"]) == ids(entries)[:1] and int(headers["X-Total-Count"]) == len(entries)
page, headers = request_api("GET", query("/api/heritage", page=999999))
assert page["data"] == [] and int(headers["X-Total-Count"]) == len(entries)
_, headers = request_api("GET", "/api/heritage")
assert "X-Total-Count" not in headers
for invalid in ({"page": 0}, {"size": 51}, {"page": ""}, {"size": ""}, {"keyword": "字" * 81}, {"category": "其他"}):
    assert call("GET", query("/api/heritage", **invalid), status=400)["code"] == 400

call("GET", "/api/me", status=401)
assert call("GET", "/api/me", token="invalid", status=401)["code"] == 401
token, username, password = register()
other, _, _ = register()
# Exercise validation before a provider can be contacted.
question = {"role": "user", "content": "什么是皮影戏？"}
answer = {"role": "assistant", "content": "一种传统戏剧"}
for invalid in ([], [answer], [question, answer], [question, question, question],
                [{"role": "user", "content": " "}], [question, answer] * 7 + [question]):
    call("POST", chat, {"messages": invalid}, token, status=400)
if os.getenv("SMOKE_CHAT_UNCONFIGURED") == "1":
    call("POST", chat, {"messages": [question]}, token, status=503)

# Reject invalid requests before any external recommendation provider is called.
call("POST", recommend, {"primary": "ART", "favoriteIds": [], "venues": []}, token, status=400)

favorites = "/api/me/favorites"
first, second = favorites + "/1", favorites + "/2"
call("GET", favorites, status=401)
call("PUT", first, status=401)
call("DELETE", first, status=401)
assert call("GET", favorites, token=token)["data"] == []
call("PUT", favorites + "/9223372036854775807", token=token, status=404)
call("PUT", favorites + "/0", token=token, status=400)
call("GET", query(favorites, page=0), token=token, status=400)
call("GET", query(favorites, size=""), token=token, status=400)
assert call("PUT", first, token=token)["data"] is None
call("PUT", second, token=token)
call("PUT", first, token=token)
assert ids(call("GET", favorites, token=token)["data"]) == [2, 1]
page, headers = request_api("GET", query(favorites, page=2, size=1), token=token)
assert ids(page["data"]) == [1] and int(headers["X-Total-Count"]) == 2
assert call("GET", favorites, token=other)["data"] == []
call("PUT", first, token=other)
assert call("DELETE", first, token=token)["data"] is None
call("DELETE", first, token=token)
assert ids(call("GET", favorites, token=token)["data"]) == [2]
assert ids(call("GET", favorites, token=other)["data"]) == [1]

call("PUT", "/api/me", {"nickname": "皮影访客", "bio": "我的非遗笔记"}, token)
assert call("GET", "/api/me", token=token)["data"]["nickname"] == "皮影访客"
draft = {"name": "测试皮影", "shape": "scholar", "palette": "cinnabar", "x": 0.5, "y": 0.6, "angle": 15}
call("POST", "/api/works", {**draft, "x": 2}, token, 400)
work = call("POST", "/api/works", draft, token, 201)["data"]
path = "/api/works/" + str(work["id"])
assert len(call("GET", "/api/works", token=token)["data"]) == 1
assert call("GET", "/api/works", token=other)["data"] == []
call("PUT", path, draft, other, 404)
call("DELETE", path, token=other, status=404)
draft["name"] = "已编辑"
assert call("PUT", path, draft, token)["data"]["name"] == "已编辑"
call("DELETE", path, token=token)
assert call("GET", "/api/works", token=token)["data"] == []

# 修改密码后旧令牌须立即失效，需使用新密码重新登录。
pw_path = "/api/me/password"
new_password = "NewPass789!"
call("PUT", pw_path, {"currentPassword": password, "newPassword": new_password}, status=401)
call("PUT", pw_path, {"currentPassword": "WrongPass1!", "newPassword": new_password}, token, 400)
call("PUT", pw_path, {"currentPassword": password, "newPassword": password}, token, 400)
assert call("PUT", pw_path, {"currentPassword": password, "newPassword": new_password}, token)["data"] is None
call("GET", "/api/me", token=token, status=401)
call("GET", "/api/me/favorites", token=token, status=401)
call("POST", "/api/auth/login", {"username": username, "password": password}, status=401)
fresh_token = call("POST", "/api/auth/login", {"username": username, "password": new_password})["data"]["token"]
assert call("GET", "/api/me", token=fresh_token)["data"]["username"] == username

# 工坊作品 PNG 上传、幂等去重、筛选分页、图片读取、跨账号隔离与删除。
import base64
png_bytes = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+X2dIAAAAASUVORK5CYII="
)

def upload_craft(fields, filename, content_type, data, bearer=None, status=201):
    boundary = "----FeiyiSmoke" + uuid.uuid4().hex
    chunks = []
    for k, v in fields.items():
        chunks.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode())
    chunks.append(
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"image\"; filename=\"{filename}\"\r\n"
        f"Content-Type: {content_type}\r\n\r\n".encode() + data + b"\r\n"
    )
    chunks.append(f"--{boundary}--\r\n".encode())
    headers = {"Content-Type": f"multipart/form-data; boundary={boundary}"}
    if bearer:
        headers["Authorization"] = "Bearer " + bearer
    req = urllib.request.Request(base + "/api/craft-works", b"".join(chunks), headers, method="POST")
    try:
        reply = urllib.request.urlopen(req, timeout=8)
    except urllib.error.HTTPError as error:
        reply = error
    with reply:
        body = json.load(reply)
        assert reply.status == status, (reply.status, body)
        return body

cid = str(uuid.uuid4())
fields = {
    "clientId": cid,
    "kind": "paper_cut",
    "title": "冒烟剪纸",
    "createdAt": "2026-12-18T05:00:00Z",
    "schemaVersion": "1",
}
upload_craft(fields, f"paper_cut-{cid}.png", "image/png", png_bytes, bearer=None, status=401)
upload_craft(fields, f"paper_cut-{cid}.png", "image/png", b"not-a-png-file", bearer=fresh_token, status=400)
created = upload_craft(fields, f"paper_cut-{cid}.png", "image/png", png_bytes, bearer=fresh_token, status=201)["data"]
duplicate = upload_craft(fields, f"paper_cut-{cid}.png", "image/png", png_bytes, bearer=fresh_token, status=200)["data"]
assert duplicate["id"] == created["id"] and created["clientId"] == cid
craft_page, craft_headers = request_api("GET", query("/api/craft-works", kind="paper_cut", page=1, size=10), token=fresh_token)
assert [w["id"] for w in craft_page["data"]] == [created["id"]] and int(craft_headers["X-Total-Count"]) == 1
assert call("GET", query("/api/craft-works", kind="tie_dye"), token=fresh_token)["data"] == []
img_req = urllib.request.Request(base + created["imageUrl"], headers={"Authorization": "Bearer " + fresh_token})
with urllib.request.urlopen(img_req, timeout=8) as img_reply:
    assert img_reply.status == 200 and img_reply.headers.get_content_type() == "image/png"
    assert img_reply.read() == png_bytes
call("GET", created["imageUrl"], token=other, status=404)
call("DELETE", f"/api/craft-works/{created['id']}", token=other, status=404)
assert call("DELETE", f"/api/craft-works/{created['id']}", token=fresh_token)["data"] is None
assert call("GET", "/api/craft-works", token=fresh_token)["data"] == []

# 个人偏好设置：默认值、局部 PATCH 合并、非法字段/枚举校验、跨账号隔离。
call("GET", "/api/me/preferences", status=401)
default_prefs = call("GET", "/api/me/preferences", token=fresh_token)["data"]
assert default_prefs == {
    "appearance": {"themeMode": "system", "accentColor": "cinnabar"},
    "assistant": {"enabled": True, "responseStyle": "brief"},
}, default_prefs
for bad in ({}, {"appearance": {}}, {"unknown": 1}, {"appearance": {"extra": "x"}},
            {"appearance": {"themeMode": "neon"}}, {"assistant": {"enabled": "true"}}):
    call("PATCH", "/api/me/preferences", bad, fresh_token, 400)
disabled = call("PATCH", "/api/me/preferences", {"assistant": {"enabled": False}}, fresh_token)["data"]
assert disabled["appearance"] == default_prefs["appearance"] and disabled["assistant"]["enabled"] is False
patched = call("PATCH", "/api/me/preferences", {"appearance": {"themeMode": "dark"}}, fresh_token)["data"]
assert patched == {
    "appearance": {"themeMode": "dark", "accentColor": "cinnabar"},
    "assistant": {"enabled": False, "responseStyle": "brief"},
}, patched
assert call("GET", "/api/me/preferences", token=fresh_token)["data"] == patched
assert call("GET", "/api/me/preferences", token=other)["data"] == default_prefs
restored = call("PATCH", "/api/me/preferences", {"assistant": {"enabled": True}}, fresh_token)["data"]
assert restored["assistant"] == default_prefs["assistant"] and restored["appearance"] == patched["appearance"]

# 6 题非遗兴趣画像：公开题库、未测为 null、版本冲突 409、缺题/重复/非法 400、提交算分与跨账号隔离。
quiz = call("GET", "/api/heritage-personality/questions")["data"]
assert quiz["quizVersion"] == "ich-interest-v1" and len(quiz["questions"]) == 6
assert all(len(q["options"]) == 3 for q in quiz["questions"])
call("GET", "/api/me/heritage-personality", status=401)
assert call("GET", "/api/me/heritage-personality", token=fresh_token)["data"] is None
call("POST", "/api/me/heritage-personality", {"quizVersion": "old-v0", "answers": []}, fresh_token, 409)
call("POST", "/api/me/heritage-personality",
     {"quizVersion": "ich-interest-v1", "answers": [{"questionId": "q1", "optionId": "a"}]}, fresh_token, 400)
call("POST", "/api/me/heritage-personality",
     {"quizVersion": "ich-interest-v1", "answers": [{"questionId": "q1", "optionId": "a"}] * 6}, fresh_token, 400)
# q1=a(CRAFT), q2=a(MUSIC), q3=a(ART), q4=c(CRAFT), q5=a(OPERA), q6=b(CRAFT) -> CRAFT=3, primary=CRAFT
answers = [
    {"questionId": "q1", "optionId": "a"},
    {"questionId": "q2", "optionId": "a"},
    {"questionId": "q3", "optionId": "a"},
    {"questionId": "q4", "optionId": "c"},
    {"questionId": "q5", "optionId": "a"},
    {"questionId": "q6", "optionId": "b"},
]
submitted = call("POST", "/api/me/heritage-personality",
                 {"quizVersion": "ich-interest-v1", "answers": answers}, fresh_token)["data"]
assert submitted["typeCode"] == "CRAFT" and submitted["title"] == "传统技艺"
assert submitted["primaryAxis"] == "CRAFT" and submitted["secondaryAxis"] == "MUSIC"
assert submitted["scores"] == [3, 1, 1, 1, 0, 0] and submitted["choices"] == [0, 0, 0, 2, 0, 1]
assert call("GET", "/api/me/heritage-personality", token=fresh_token)["data"] == submitted
assert call("GET", "/api/me/heritage-personality", token=other)["data"] is None
print("PASS: HTTP checks (chat authorization/validation, catalog, covers, details, favorites, auth, password, works, craft works, preferences, personality, isolation)")
