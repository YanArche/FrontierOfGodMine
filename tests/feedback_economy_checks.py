import base64
import io
import os
import secrets
import sys
import tempfile
import time
import uuid
from pathlib import Path
from PIL import Image

with tempfile.TemporaryDirectory() as folder:
    owner, admin, player, peer = [str(uuid.uuid4()) for _ in range(4)]
    os.environ.update(WOIDWATCH_DATABASE=str(Path(folder)/"test.sqlite"),
                      WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48), WOIDWATCH_OWNER_ID=owner)
    sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"accounts"))
    from service import app, database, digest
    app.config.update(GAME_READY=lambda:True,ECONOMY_TOKEN="trusted-bridge")
    tokens={pid:secrets.token_urlsafe() for pid in (owner,admin,player,peer)}
    with database() as db:
        for i,(ident,token) in enumerate(tokens.items()):
            name=("Owner","Admin","Player","Peer")[i]
            db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(ident,name,"unused",1))
            db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(token),name,time.time()+300))
    client=app.test_client()
    def call(path, ident, **body):
        return client.post("/desktop/"+path,json=body,headers={"Authorization":"Bearer "+tokens[ident]})
    def bridge(body, token="trusted-bridge", address="127.0.0.1"):
        return client.post("/internal/economy",json=body,headers={"Authorization":"Bearer "+token},
                           environ_overrides={"REMOTE_ADDR":address})
    assert call("admin/role",owner,id=admin,role="admin").status_code==200
    output=io.BytesIO()
    Image.frombytes("RGB",(300,300),os.urandom(270000)).save(output,"PNG")
    pic=base64.b64encode(output.getvalue()).decode()
    params=dict(op=str(uuid.uuid4()),title="Quest failure",category="quests",
                description="The quest no longer progresses.",version="1.0",screenshots=[pic,pic])
    report=call("feedback/create",player,**params)
    assert report.status_code==200,report.status_code
    ident=report.json["id"]
    assert call("feedback/create",player,**params).json["id"]==ident
    assert call("feedback/screenshot",player,id=ident,pos=1).status_code==200
    assert call("feedback/screenshot",peer,id=ident,pos=0).status_code==404
    assert call("feedback/screenshot",admin,id=ident,pos=0).status_code==200
    assert call("feedback/list",peer,manage=True).status_code==403
    assert call("feedback/list",peer).json["reports"]==[]
    assert call("feedback/list",player).json["reports"][0]["nickname"]=="Player"
    update=dict(id=ident,expected="new",status="accepted",reward=7,note="Confirmed")
    assert call("feedback/moderate",peer,**update).status_code==403
    assert call("feedback/moderate",admin,**update).status_code==409
    assert call("feedback/moderate",admin,**(update|dict(reward=0))).status_code==200
    update["expected"]="accepted"
    assert call("feedback/moderate",admin,**update).status_code==200
    assert call("feedback/moderate",admin,**update).status_code==200
    assert call("feedback/moderate",admin,**(update|dict(reward=8))).status_code==409
    assert len(call("feedback/list",admin,manage=True,status="accepted",category="quests").json["reports"])==1
    assert call("feedback/create",player,**(params|dict(op=str(uuid.uuid4()),screenshots=["bad"]))).status_code==400
    for _ in range(2):
        assert call("feedback/create",player,**(params|dict(op=str(uuid.uuid4()),screenshots=[]))).status_code==200
    assert call("feedback/create",player,**(params|dict(op=str(uuid.uuid4()),screenshots=[]))).status_code==429
    grant=dict(name="Player",amount=4,note="Contest",op=str(uuid.uuid4()))
    assert call("coins/grant",peer,**grant).status_code==403
    assert call("coins/grant",admin,**grant).status_code==200
    assert call("coins/grant",admin,**grant).status_code==200
    assert call("coins/grant",admin,**(grant|dict(amount=5))).status_code==409
    promo=call("coins/promo/create",admin,amount=3,hours=1,uses=1).json["code"]
    ticket=call("wardrobe/ticket",player).json["ticket"]
    admin_ticket=call("wardrobe/ticket",admin).json["ticket"]
    def scoped(path, token=ticket, **body):
        return client.post("/desktop/"+path,json=body,headers={"Authorization":"Bearer "+token})
    assert scoped("coins/history").json["balance"]==11
    assert scoped("coins/grant",admin_ticket,**grant).status_code==401
    assert scoped("coins/promo/create",admin_ticket,amount=3,hours=1,uses=1).status_code==401
    assert scoped("coins/promo/redeem",code=promo).status_code==200
    assert scoped("coins/history").json["balance"]==14
    with database() as db:
        db.execute("UPDATE wardrobe_tickets SET expires=0 WHERE ticket=?",(digest(ticket),))
    assert scoped("coins/history").status_code==401
    assert call("coins/promo/redeem",player,code=promo).status_code==409
    assert call("coins/promo/redeem",peer,code=promo).status_code==409
    expired=call("coins/promo/create",admin,amount=3,hours=1,uses=2).json["code"]
    with database() as db:
        db.execute("UPDATE coin_promos SET expires=0 WHERE hash=?",(digest(expired),))
    assert call("coins/promo/redeem",player,code=expired).status_code==404
    advancement=dict(kind="advancement",account=player,key="minecraft:nether/all_effects")
    assert bridge(advancement,"invalid").status_code==403
    assert bridge(advancement,address="192.0.2.5").status_code==403
    assert bridge(advancement).status_code==200 and bridge(advancement).status_code==200
    event=dict(kind="activity",account=player,seconds=30)
    for _ in range(119):
        assert bridge(event|dict(op=str(uuid.uuid4()))).status_code==200
    current=call("coins/history",player).json
    assert current["active_seconds"]==3570 and current["balance"]==19
    mid=event|dict(op=str(uuid.uuid4()),seconds=10)
    assert bridge(mid).status_code==200 and bridge(mid).status_code==200
    assert call("coins/history",player).json["active_seconds"]==3580
    before_restart=event|dict(op=str(uuid.uuid4()),seconds=23)
    import importlib
    import service
    restarted=importlib.reload(service)
    restarted.app.config.update(GAME_READY=lambda:True,ECONOMY_TOKEN="trusted-bridge")
    client=restarted.app.test_client()
    assert call("coins/history",player).json["active_seconds"]==3580
    assert bridge(before_restart).status_code==200 and bridge(before_restart).status_code==200
    after=call("coins/history",player).json
    assert after["balance"]==20 and after["active_seconds"]==3 and len(after["operations"])==5
    fresh=call("wardrobe/ticket",player).json["ticket"]
    assert scoped("wardrobe",fresh,op="claim",item="cape_2").status_code==409
    assert scoped("wardrobe",fresh,op="buy",item="cape_2",price=0).status_code==409
    assert scoped("wardrobe",fresh,op="buy",item="cape_2",price=1).json["balance"]==19
    assert scoped("wardrobe",fresh,op="buy",item="cape_2",price=1).json["balance"]==19
    assert scoped("coins/history",fresh).json["balance"]==19
    assert scoped("wardrobe",fresh,op="equip",item="cape_2").json["cape"]=="cape_2"
    rejoin=call("wardrobe/ticket",player).json["ticket"]
    snapshot=scoped("wardrobe",rejoin).json
    assert snapshot["cape"]=="cape_2" and snapshot["balance"]==19
    assert call("wardrobe",peer,op="buy",item="cape_2",price=1).status_code==422
    assert not call("wardrobe",peer).json["owned"]
    print("PASS: reports, screenshots, privacy, rate limit, roles, awards, promo limits and expiry, trusted time and replay")
