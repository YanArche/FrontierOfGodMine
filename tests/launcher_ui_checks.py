"""Run Swing UI checks against an isolated copy of the deployed account API."""
import os
import secrets
import subprocess
import sys
import threading
import time
import uuid
from pathlib import Path

from werkzeug.security import generate_password_hash
from werkzeug.serving import make_server

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]).resolve()
resources = Path(sys.argv[2]).resolve()
output.mkdir(parents=True, exist_ok=True)
owner = str(uuid.uuid4())
os.environ.update(WOIDWATCH_DATABASE=str(output / "qa.sqlite"),
                  WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48), WOIDWATCH_OWNER_ID=owner)
sys.path.insert(0,str(repo/"accounts"))
from service import app, database

app.config["GAME_READY"] = lambda: True
passwords = {name: secrets.token_urlsafe(24) for name in ("TestPlayer", "TestOwner")}
identities = {"TestPlayer": str(uuid.uuid4()), "TestOwner": owner}
with database() as db:
    for name, password in passwords.items():
        db.execute("INSERT INTO password_users VALUES(?,?,?,?)",
                   (identities[name],name,generate_password_hash(password),int(time.time())))

@app.before_request
def wallet_fixture():
    from flask import request, abort
    if request.path!="/desktop/coins/history":
        return
    mode=(output/"mode").read_text()
    if mode=="error":
        abort(503)
    with database() as db:
        db.execute("DELETE FROM coin_ledger")
        if mode=="positive":
            db.execute("INSERT INTO coin_ledger(account,amount,source,op,note,created) VALUES(?,?,?,?,?,?)",
                       (identities["TestPlayer"],19,"staff","ui-fixture","",int(time.time())))

@app.after_request
def optional_statistics(response):
    from flask import request, jsonify
    if (request.path=="/desktop/admin/players" and response.status_code==200
            and (output/"mode").read_text()=="modern"):
        body=response.get_json()
        for row in body["players"]:
            row.update(balance=19,active_seconds=7320,play_ticks=216000,player_kills=4)
        return jsonify(body)
    return response

client = app.test_client()
for name, path in (("TestPlayer","player"),("TestOwner","owner")):
    response=client.post("/desktop/login",json={"name":name,"password":passwords[name]})
    assert response.status_code==200
    (output/path).write_text(response.json["token"],encoding="ascii")

server=make_server("127.0.0.1",18787,app)
thread=threading.Thread(target=server.serve_forever,daemon=True)
thread.start()
jar=repo/"dist/woidwatch.jar"
cp=os.pathsep.join(map(str,(jar,repo/"lib/gson.jar",output)))
try:
    subprocess.run(["javac","-encoding","UTF-8","-cp",cp,"-d",str(output),
                    str(repo/"tests/LauncherUiChecks.java")],check=True)
    subprocess.run(["java",f"-Dfrontier.resources={resources}","-Dsun.java2d.uiScale=1.5",
                    "-cp",cp,"LauncherUiChecks",str(output)],check=True,timeout=90,
                   env=os.environ|{"LOCALAPPDATA":str(output/"profile")})
finally:
    server.shutdown()
    for path in ("owner","player"):
        (output/path).unlink(missing_ok=True)
