"""Temporary account DB, real HTTP and Java TCP bridges. Run with JDK 21."""
import base64
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile
import threading
import time

from waitress import create_server

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "accounts"))

with tempfile.TemporaryDirectory(prefix="woidwatch-relay-") as directory:
    os.environ["WOIDWATCH_DATABASE"] = str(Path(directory) / "qa.sqlite")
    os.environ["WOIDWATCH_COOKIE_KEY"] = secrets.token_urlsafe(40)
    from service import app, database, digest

    app.config["GAME_READY"] = lambda: True
    client = app.test_client()

    def register(name):
        code = secrets.token_urlsafe(24)
        with database() as db:
            db.execute("INSERT INTO invites VALUES(?,?)", (digest(code), time.time() + 100))
        response = client.post("/desktop/register", json={
            "name": name, "password": "Temporary relay check password", "invite": code,
        })
        assert response.status_code == 200, response.status_code
        return response.json["token"]

    def bearer(token):
        return {"Authorization": "Bearer " + token}

    def post(token, op, status=200, **fields):
        response = client.post("/desktop/worlds", headers=bearer(token), json={"op": op, **fields})
        assert response.status_code == status, (op, response.status_code, status)
        return response.json

    def social(token, op, target):
        response = client.post("/desktop/social", headers=bearer(token), json={"op": op, "target": target})
        assert response.status_code == 200, (op, response.status_code)

    host, guest, outsider = (register(name) for name in ("Host", "Guest", "Other"))
    social(guest, "request", "Host")
    social(host, "accept", "Guest")
    scoped = client.post("/desktop/wardrobe/ticket", headers=bearer(host), json={}).json["ticket"]
    post("invalid", "view", 401)
    world = post(scoped, "open")["world"]
    post(host, "open", 409)
    post(outsider, "open", 200)
    post(host, "invite", 403, world=world, target="Other")
    post(host, "invite", world=world, target="gUeSt")
    assert post(guest, "view")["invitations"] == [{"world": world, "owner": "Host"}]
    post(outsider, "join", 403, world=world)
    pair = post(guest, "join", world=world)["pair"]
    post(guest, "join", 409, world=world)
    post(outsider, "close", 403, world=world)
    post(outsider, "exchange", 403, world=world, pair=pair, seq=0, bytes="")
    post(guest, "exchange", 400, world=world, pair=pair, seq=0, bytes="%bad")
    post(guest, "exchange", 400, world=world, pair=pair, seq=0, bytes="a" * 49153)
    payload = base64.b64encode(b"relay").decode()
    post(guest, "exchange", world=world, pair=pair, seq=0, bytes=payload)
    post(guest, "exchange", 409, world=world, pair=pair, seq=0, bytes=payload)
    assert post(host, "exchange", world=world, pair=pair, seq=0, bytes="")["bytes"] == payload
    post(host, "verify", 403, world=world, target="Guest", challenge="aabb")
    grant = client.post("/desktop/game-ticket", headers=bearer(guest), json={}).json
    assert client.post("/session/minecraft/join", json={
        "serverId": "aabb", "selectedProfile": grant["profile"], "accessToken": grant["ticket"],
    }).status_code == 204
    post(outsider, "verify", 403, world=world, target="Guest", challenge="aabb")
    assert post(host, "verify", world=world, target="Guest", challenge="aabb") == {
        "name": "Guest", "id": grant["profile"],
    }
    post(host, "verify", 403, world=world, target="Guest", challenge="aabb")
    social(host, "block", "Guest")
    post(guest, "exchange", 410, world=world, pair=pair, seq=1, bytes="")
    assert post(guest, "view")["invitations"] == []
    social(host, "unblock", "Guest")
    social(host, "request", "Guest")
    social(guest, "accept", "Host")
    post(host, "invite", world=world, target="Guest")

    server = create_server(app, host="127.0.0.1", port=0, threads=6)
    service = threading.Thread(target=server.run, daemon=True)
    service.start()
    classes = str(Path(directory) / "classes")
    gson = str(ROOT / "lib/gson.jar")
    try:
        subprocess.run(["javac", "-cp", gson, "-d", classes,
                        str(ROOT / "wardrobe/ww/WorldTransport.java"),
                        str(ROOT / "tests/WorldTransportChecks.java")], check=True, timeout=30)
        subprocess.run(["java", "-cp", os.pathsep.join((classes, gson)), "ww.WorldTransportChecks"],
                       env=dict(os.environ, WW_QA_URL=f"http://127.0.0.1:{server.effective_port}/desktop/worlds",
                                WW_QA_HOST=host, WW_QA_GUEST=guest, WW_QA_WORLD=world),
                       check=True, timeout=40)
    finally:
        server.close()
        service.join(timeout=5)
    post(host, "close", world=world)
    post(guest, "join", 410, world=world)
    assert post(guest, "view")["invitations"] == []
    print("PASS relay authorization, bounds, ordered chunks, game proof, blocks and world shutdown")
