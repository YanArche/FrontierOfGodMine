"""End-to-end check of the actual desktop/mobile social contract; temporary accounts only."""
import base64
import io
import os
from pathlib import Path
import secrets
import sys
import tempfile
import time

from PIL import Image

with tempfile.TemporaryDirectory() as tmp:
    os.environ.update(WOIDWATCH_DATABASE=str(Path(tmp)/"friend_chat.sqlite"), WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48))
    sys.path.insert(0,str(Path(__file__).resolve().parents[2]/"accounts"))
    from service import app, database, digest
    app.config["GAME_READY"]=lambda:True
    client=app.test_client()

    def account(name):
        invite=secrets.token_urlsafe()
        with database() as db:
            db.execute("INSERT INTO invites VALUES(?,?)",(digest(invite),time.time()+300))
        registration=client.post("/desktop/register",json=dict(name=name,invite=invite,password="testing passwords over here"))
        assert registration.status_code==200, registration.status_code
        return {"Authorization":"Bearer "+registration.json["token"]}

    mobile, desktop, other = (account(n) for n in ("Mobile","Desktop","Stranger"))
    def social(headers, op, target="", **extra):
        return client.post("/desktop/social",headers=headers,json=dict(op=op,target=target,**extra))
    assert social(mobile, "messages", "Desktop").status_code==403
    assert social(mobile, "request", "Desktop").status_code==200
    assert social(desktop, "accept", "Mobile").json["friends"]==["Mobile"]
    assert social(mobile, "view").json["friends"]==["Desktop"]
    assert social(other,"messages","Desktop").status_code==403
    assert social(mobile,"message","Desktop",body="Привет с телефона 🙂").status_code==200
    result=social(desktop,"messages","Mobile").json["messages"]
    assert [(r["sender"],r["body"]) for r in result]==[("Mobile","Привет с телефона 🙂")]
    assert social(desktop,"message","Mobile",body="Ответ с ПК").status_code==200
    assert social(mobile,"messages","Desktop").json["messages"][-1]["body"]=="Ответ с ПК"

    png=io.BytesIO()
    Image.new("RGBA",(64,64),(84,91,254,255)).save(png,format="PNG")
    content=base64.b64encode(png.getvalue()).decode("ascii")
    assert client.post("/desktop/wardrobe",headers=desktop,json=dict(op="skin",skin=content)).status_code==200
    profile=client.get("/wardrobe/player/Desktop",headers=mobile).json
    assert profile["member"] and set(profile)=={"member","skin","accessory","hat","cape","title"}
    face=Image.open(io.BytesIO(base64.b64decode(profile["skin"])))
    assert face.size==(64,64) and face.getpixel((8,8))==(84,91,254,255)
    assert social(mobile,"message","Desktop",body="\n").status_code==400
    assert social(mobile,"message","Desktop",body="🙂"*501).status_code==400
    with database() as db:
        db.executemany("INSERT INTO friend_messages(first,second,sender,body,sent) VALUES(?,?,?,?,?)",
                       [("Desktop","Mobile","Desktop","🙂"*500,int(time.time()))]*100)
    full=social(mobile,"messages","Desktop")
    assert len(full.json["messages"])==100 and 131072 < len(full.data) < 768*1024
    assert len(full.json["messages"][0]["body"])==500
    assert social(mobile,"remove","Desktop").json["friends"]==[]
    assert social(desktop,"messages","Mobile").status_code==403

print("PASS: temporary accounts, shared bidirectional chat, authentication, real PNG, full emoji history and friend removal.")
