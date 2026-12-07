"""Render actual Swing components headlessly against loopback with two synthetic accounts."""
import base64
import io
import json
import os
import secrets
import socket
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

from PIL import Image, ImageDraw
from werkzeug.serving import make_server

project=Path(__file__).resolve().parents[1]
output=project/"dist"/"desktop-social-smoke"
output.mkdir(parents=True,exist_ok=True)
sys.path.insert(0,str(project/"accounts"))

with tempfile.TemporaryDirectory(prefix="voidwatch-desktop-social-visual-") as tmp:
    os.environ.update(WOIDWATCH_DATABASE=str(Path(tmp)/"desktop-social.sqlite"),
                      WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48))
    with socket.socket() as test:
        if test.connect_ex(("127.0.0.1",18787))==0:
            raise RuntimeError("Shared loopback port occupied: do not touch any running service")
    from service import app, database, digest
    app.config["GAME_READY"]=lambda:True
    tokens={name:secrets.token_urlsafe(48) for name in ("AmberQA","BerylQA")}
    skin=Image.new("RGBA",(64,64))
    pixels=ImageDraw.Draw(skin)
    pixels.rectangle((8,8,15,15), fill="#E3BEAB")
    pixels.rectangle((8,8,15,9), fill="#653B9A")
    pixels.rectangle((8,8,8,15), fill="#653B9A")
    pixels.rectangle((15,8,15,15), fill="#653B9A")
    pixels.point((10,12), fill="#114632")
    pixels.point((13,12), fill="#114632")
    buffer=io.BytesIO()
    skin.save(buffer,format="PNG")
    with database() as db:
        for index,(name,token) in enumerate(tokens.items()):
            db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(f"00000000-0000-0000-0000-{index:012d}",name,"unused",1))
            db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(token),name,time.time()+300))
        db.execute("INSERT INTO wardrobes VALUES(?,?)",("AmberQA",json.dumps({"skin":base64.b64encode(buffer.getvalue()).decode()})))
    client=app.test_client()
    def call(name,op,target,**more):
        response=client.post("/desktop/social",json=dict(op=op,target=target,**more),
                             headers={"Authorization":"Bearer "+tokens[name]})
        assert response.status_code==200,(op,response.status_code)
        return response.json
    call("AmberQA","request","BerylQA")
    call("BerylQA","accept","AmberQA")
    assert call("AmberQA","launcher_heartbeat","")["ttlSeconds"]==90
    call("AmberQA","message","BerylQA",body="Добро пожаловать на Фронтир.")
    server=make_server("127.0.0.1",18787,app,threaded=True)
    thread=threading.Thread(target=server.serve_forever,daemon=True)
    thread.start()
    try:
        env=dict(os.environ,LOCALAPPDATA=str(output/"profile"),VW_SYNTHETIC_TOKEN=tokens["BerylQA"])
        subprocess.run([sys.argv[1],"-Djava.awt.headless=true","-cp",
                        os.pathsep.join(map(str,(project/"dist"/"woidwatch.jar",project/"lib"/"gson.jar",output/"classes"))),
                        "DesktopSocialUiSmoke", str(output),"chat"],env=env,timeout=75,check=True)
        other=call("AmberQA","messages","BerylQA")["messages"]
        assert [x["sender"] for x in other]==["AmberQA","BerylQA"]
        assert other[1]["body"]=="Сообщение из тестового клиента."
        print("PASS screenshot fixture and reverse account received the UI reply")
    finally:
        server.shutdown()
        thread.join(timeout=3)
