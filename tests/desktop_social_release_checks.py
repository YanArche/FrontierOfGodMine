"""End-to-end API smoke: synthetic accounts, fresh sqlite, no network/production."""
import os
import secrets
import sys
import tempfile
import time
from pathlib import Path

with tempfile.TemporaryDirectory(prefix="voidwatch-desktop-social-") as tmp:
    os.environ.update(WOIDWATCH_DATABASE=str(Path(tmp)/"desktop-social.sqlite"),
                      WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48))
    sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"accounts"))
    from service import app, database, digest
    app.config["GAME_READY"]=lambda:True

    tokens={name:secrets.token_urlsafe(32) for name in ("AmberQA","BerylQA","OnlookerQA")}
    with database() as db:
        for index,(name,token) in enumerate(tokens.items()):
            db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(str(index),name,"unused",1))
            db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(token),name,time.time()+300))

    client=app.test_client()
    def call(name,op="view",target="",code=200,**fields):
        response=client.post("/desktop/social",json=dict(op=op,target=target,**fields),
                             headers={"Authorization":"Bearer "+tokens[name]})
        assert response.status_code==code, (name,op,target,response.status_code,code)
        return response.json

    assert call("AmberQA","request","berylqa")["outgoing"]==["BerylQA"]
    assert call("BerylQA")["incoming"]==["AmberQA"]
    assert call("BerylQA","accept","AmberQA")["friends"]==["AmberQA"]
    assert call("AmberQA","invite","BerylQA")["sent"]==["BerylQA"]
    assert call("BerylQA")["invites"]==["AmberQA"]
    assert call("AmberQA","revoke","BerylQA")["sent"]==[]
    assert call("BerylQA")["invites"]==[]

    assert call("AmberQA")["unread"]=={}
    ids=[]
    for n in range(103):
        result=call("AmberQA","message","BerylQA",body=f"QA text {n:03}")
        ids.append(result["messages"][-1]["id"])
    assert call("AmberQA")["unread"]=={}
    assert call("BerylQA")["unread"]=={"AmberQA":103}
    latest=call("BerylQA","messages","AmberQA")
    assert latest["hasMore"] and [row["id"] for row in latest["messages"]]==ids[3:]
    assert call("BerylQA")["unread"]=={"AmberQA":103}, "loading history must not mark it read implicitly"
    older=call("BerylQA","messages","AmberQA",before=ids[3])
    assert not older["hasMore"] and [row["id"] for row in older["messages"]]==ids[:3]
    assert call("BerylQA","read","AmberQA",through=ids[99])["unread"]=={"AmberQA":3}
    assert call("BerylQA","read","AmberQA",through=ids[20])["unread"]=={"AmberQA":3}, "cursor may not move backwards"
    assert call("BerylQA","read","AmberQA",through=ids[-1])["unread"]=={}
    call("BerylQA","read","AmberQA",through=9223372036854775808,code=400)
    call("BerylQA","messages","AmberQA",before=True,code=400)
    reply=call("BerylQA","message","AmberQA",body="QA: received all 103")["messages"][-1]
    assert reply["sender"]=="BerylQA" and call("AmberQA")["unread"]=={"BerylQA":1}
    call("OnlookerQA","messages","AmberQA",code=403)
    call("OnlookerQA","read","AmberQA",through=ids[-1],code=403)
    call("AmberQA","request","OnlookerQA")
    call("OnlookerQA","accept","AmberQA")
    call("AmberQA","read","OnlookerQA",through=reply["id"],code=400)
    call("BerylQA","block","AmberQA")
    assert call("AmberQA")["unread"]=={}
    call("AmberQA","message","BerylQA",body="blocked",code=403)
    call("AmberQA","read","BerylQA",through=reply["id"],code=403)

print("PASS desktop social: friends, invitations, 103-message pagination, independent monotonic receipts, no third-party access, blocking")
