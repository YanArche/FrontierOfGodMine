from contextlib import contextmanager
import base64, io, sqlite3, sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"accounts"))
from flask import Flask, abort, request
from PIL import Image
import feedback

app=Flask(__name__)
app.testing=True
db=sqlite3.connect(":memory:")
db.execute("CREATE TABLE password_users(id TEXT PRIMARY KEY, name TEXT)")
db.executemany("INSERT INTO password_users VALUES(?,?)",[("qa","Player QA"),("admin","Admin QA"),("other","Other QA")])

@contextmanager
def database():
    with db:
        yield db

def identity(_):
    token=request.headers.get("Authorization")
    if token not in ("Bearer qa","Bearer admin","Bearer other"):
        abort(401)
    user=token.removeprefix("Bearer ")
    return user,"owner" if user=="admin" else "player"

def credit(*a,**k):
    raise AssertionError("Creating reports must never award coins")

feedback.install(app,database,identity,credit)
client=app.test_client()
def post(path,body,who="qa"):
    return client.post("/desktop/feedback/"+path,json=body,headers={"Authorization":"Bearer "+who})

pic=io.BytesIO()
Image.new("RGB",(110,210),"purple").save(pic,format="PNG")
body=dict(title="Android QA report",description="[Мобильное устройство · Android]\nШаги воспроизведения багрепорта\n\nТехнические данные:\nМодель: QA Redmi\nAndroid: 15 (API 35)\nWoidWatch: 1.1.11-android (10000017)\nФизическая ОЗУ: 7655 МиБ\nЛимит Minecraft: 2560 МиБ",version="Android 1.1.11-android (10000017)",category="launcher",op="f74d2434-6cb2-4c79-98e5-a5d4045e1221",screenshots=[base64.b64encode(pic.getvalue()).decode()])
assert client.post("/desktop/feedback/create",json=body).status_code==401
first=post("create",body)
assert first.status_code==200, first.data
ident=first.json["id"]
assert post("create",body).json["id"]==ident
assert post("list",{},"other").json["reports"]==[]
assert post("list",{"manage":True},"other").status_code==403
reports=post("list",{"manage":True},"admin").json["reports"]
assert len(reports)==1 and reports[0]["id"]==ident and reports[0]["screenshots"]==1
assert reports[0]["version"]==body["version"] and reports[0]["description"]==body["description"]
assert db.execute("SELECT COUNT(*) FROM bug_screenshots").fetchone()[0]==1
bad=dict(body,op="f74d2434-6cb2-4c79-98e5-a5d4045e1222",screenshots=["this-is-not-a-valid-screenshot"])
assert post("create",bad).status_code==400
plain=dict(body,op="f74d2434-6cb2-4c79-98e5-a5d4045e1223",description="[Мобильное устройство · Android]\nШаги воспроизведения багрепорта",screenshots=[])
assert post("create",plain).status_code==200
assert "Модель" not in post("list",{}).json["reports"][0]["description"]
print("PASS: auth, private reports, mobile marker, optional diagnostics, PNG, retry deduplication, bad attachment, shared admin queue")
