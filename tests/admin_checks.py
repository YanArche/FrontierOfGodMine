import os
import secrets
import sys
import tempfile
import time
import uuid
from pathlib import Path

with tempfile.TemporaryDirectory() as folder:
    owner, teammate, player = (str(uuid.uuid4()) for _ in range(3))
    os.environ.update(WOIDWATCH_DATABASE=str(Path(folder)/"test.sqlite"),
                      WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48), WOIDWATCH_OWNER_ID=owner)
    sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"accounts"))
    from service import app, database, digest

    tokens = {name: secrets.token_urlsafe(24) for name in ("Owner","Teammate","Player")}
    with database() as db:
        for name, account in zip(tokens,(owner,teammate,player)):
            db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(account,name,"unused",1))
            db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(tokens[name]),name,time.time()+300))

    stats = Path(folder) / "stats"
    stats.mkdir()
    (stats / f"{owner}.json").write_text(
        '{"stats":{"minecraft:custom":{"minecraft:play_time":144000,"minecraft:player_kills":4}}}')
    with database() as db:
        db.execute("INSERT INTO active_clock VALUES(?,?)",(owner,123))
        db.executemany("INSERT INTO coin_ledger(account,amount,source,op,note,created) VALUES(?,?,?,?,?,?)",
                       [(owner,2,"activity","test:activity","",1),(owner,-1,"cosmetic","test:purchase","",1)])
    app.config["GAME_STATS_DIRECTORY"] = stats
    app.config["GAME_READY"] = lambda: True
    client = app.test_client()
    def headers(name):
        return {"Authorization": "Bearer "+tokens[name]}
    def roles(name):
        return client.post("/desktop/admin/players",headers=headers(name),json={})
    def assign(name,target,role):
        return client.post("/desktop/admin/role",headers=headers(name),json={"id":target,"role":role})

    assert roles("Player").status_code == 403
    assert roles("Owner").json["role"] == "owner"
    rows = {row["name"]: row for row in roles("Owner").json["players"]}
    assert (rows["Owner"]["balance"],rows["Owner"]["active_seconds"]) == (1,7323)
    assert (rows["Owner"]["play_ticks"],rows["Owner"]["player_kills"]) == (144000,4)
    assert "play_ticks" not in rows["Player"]
    assert assign("Owner",owner,"player").status_code == 403
    assert assign("Owner",teammate,"moderator").status_code == 200
    assert roles("Teammate").json["role"] == "moderator"
    assert assign("Teammate",player,"admin").status_code == 403
    assert assign("Owner",teammate,"admin").status_code == 200
    assert roles("Teammate").json["role"] == "admin"
    assert assign("Teammate",player,"admin").status_code == 403
    assert assign("Owner",teammate,"player").status_code == 200
    assert roles("Teammate").status_code == 403
    with database() as db:
        assert db.execute("SELECT COUNT(*) FROM staff_role_audit").fetchone()[0] == 3
    print("PASS: owner, moderation, assignment, revocation and role audit")
