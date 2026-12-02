import os
import secrets
import sys
import tempfile
import time
from pathlib import Path

with tempfile.TemporaryDirectory() as temporary:
    os.environ.update(WOIDWATCH_DATABASE=str(Path(temporary)/"test.sqlite"),
                      WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48))
    sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"accounts"))
    from service import app, database, digest
    app.config["GAME_READY"]=lambda:True
    client=app.test_client()
    tokens={name:secrets.token_urlsafe() for name in ("Alice","Bobby","Other")}
    with database() as db:
        for index,(name,token) in enumerate(tokens.items()):
            db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(str(index),name,"unused",1))
            db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(token),name,time.time()+300))

    def action(name, op, target, body=None, token=None):
        data=dict(op=op,target=target)
        if body is not None:
            data["body"]=body
        return client.post("/desktop/social",json=data,
                           headers={"Authorization":"Bearer "+(token or tokens[name])})

    assert action("Alice","message","Bobby","Hi").status_code==403
    assert action("Alice","request","Bobby").status_code==200
    assert action("Bobby","accept","Alice").status_code==200
    assert action("Alice","message","Bobby"," ").status_code==400
    assert action("Alice","message","Bobby","x"*501).status_code==400
    assert action("Alice","message","bobby"," Hello ").json["messages"][0]["body"]=="Hello"
    ticket=client.post("/desktop/wardrobe/ticket",json={},
                       headers={"Authorization":"Bearer "+tokens["Bobby"]}).json["ticket"]
    assert action("Bobby","messages","Alice",token=ticket).json["messages"][0]["sender"]=="Alice"
    assert action("Bobby","message","Alice","Reply",ticket).status_code==200
    assert len(action("Alice","messages","Bobby").json["messages"])==2
    assert action("Other","messages","Alice").status_code==403
    assert action("Alice","block","Bobby").status_code==200
    assert action("Bobby","message","Alice","Blocked").status_code==403
    assert action("Alice","messages","Bobby").status_code==403
    print("PASS: private correspondence, scoped game ticket and blocking")
