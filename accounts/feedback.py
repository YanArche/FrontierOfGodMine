"""Private reports and their screenshot attachments."""
import base64
import binascii
import io
import time
from flask import abort, jsonify
from PIL import Image, UnidentifiedImageError
from economy import amount, operation, payload, staff

CATEGORIES=("crash","gameplay","quests","server","launcher","other")
STATUSES=("new","review","accepted","working","fixed","rejected","duplicate")


def bounded(data,key,minimum,maximum):
    value=data.get(key)
    if not isinstance(value,str) or not minimum<=len(value.strip())<=maximum or "\0" in value:
        abort(400)
    return value.strip()


def screenshot(data):
    if not isinstance(data,str) or len(data)>1_399_000:
        abort(400)
    try:
        raw=base64.b64decode(data,validate=True)
        with Image.open(io.BytesIO(raw)) as image:
            if image.format not in ("PNG","JPEG") or image.is_animated or image.width*image.height>8_300_000:
                abort(400)
            image.thumbnail((1600,1200))
            output=io.BytesIO()
            image.convert("RGB").save(output,format="JPEG",quality=82)
            return output.getvalue()
    except (ValueError,OSError,binascii.Error,UnidentifiedImageError,Image.DecompressionBombError):
        abort(400)


def install(app,database,identity,credit):
    with database() as db:
        db.executescript("""
            CREATE TABLE IF NOT EXISTS bug_reports (
                id INTEGER PRIMARY KEY, account TEXT NOT NULL, nickname TEXT NOT NULL,
                version TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL,
                description TEXT NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL,
                reward INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '',
                op TEXT NOT NULL, UNIQUE(account,op));
            CREATE INDEX IF NOT EXISTS bug_reports_account ON bug_reports(account,id);
            CREATE TABLE IF NOT EXISTS bug_screenshots (
                report INTEGER NOT NULL, pos INTEGER NOT NULL, data BLOB NOT NULL,
                PRIMARY KEY(report,pos));
            CREATE TABLE IF NOT EXISTS bug_audit (
                report INTEGER NOT NULL, actor TEXT NOT NULL, status TEXT NOT NULL,
                reward INTEGER NOT NULL, note TEXT NOT NULL, created INTEGER NOT NULL);
        """)

    @app.post("/desktop/feedback/create")
    def create():
        data=payload()
        title=bounded(data,"title",4,120)
        detail=bounded(data,"description",10,5000)
        version=bounded(data,"version",1,100)
        category=data.get("category")
        op=operation(data.get("op"))
        files=data.get("screenshots",[])
        if category not in CATEGORIES or not isinstance(files,list) or len(files)>3:
            abort(400)
        now=int(time.time())
        with database() as db:
            account,_=identity(db)
            previous=db.execute("SELECT id FROM bug_reports WHERE account=? AND op=?",(account,op)).fetchone()
            if previous:
                return jsonify(id=previous[0])
            if db.execute("SELECT COUNT(*) FROM bug_reports WHERE account=? AND created>?",(account,now-3600)).fetchone()[0]>=3:
                abort(429)
        pictures=[screenshot(item) for item in files]
        with database() as db:
            account,_=identity(db)
            previous=db.execute("SELECT id FROM bug_reports WHERE account=? AND op=?",(account,op)).fetchone()
            if previous:
                return jsonify(id=previous[0])
            if db.execute("SELECT COUNT(*) FROM bug_reports WHERE account=? AND created>?",(account,now-3600)).fetchone()[0]>=3:
                abort(429)
            name=db.execute("SELECT name FROM password_users WHERE id=?",(account,)).fetchone()[0]
            key=db.execute("""
                INSERT INTO bug_reports(account,nickname,version,title,category,description,status,created,op)
                VALUES(?,?,?,?,?,?,'new',?,?)""",(account,name,version,title,category,detail,now,op)).lastrowid
            db.executemany("INSERT INTO bug_screenshots VALUES(?,?,?)",((key,i,item) for i,item in enumerate(pictures)))
        return jsonify(id=key)

    @app.post("/desktop/feedback/list")
    def listing():
        data=payload()
        status=data.get("status")
        category=data.get("category")
        before=data.get("before",2**63-1)
        if status not in (None,*STATUSES) or category not in (None,*CATEGORIES) or type(before) is not int or not 1<=before<=2**63-1:
            abort(400)
        with database() as db:
            account,role=identity(db)
            query="r.id<?"
            args=[before]
            if data.get("manage") is True:
                if role=="player":
                    abort(403)
            else:
                query+=" AND r.account=?";args.append(account)
            if status:
                query+=" AND r.status=?";args.append(status)
            if category:
                query+=" AND r.category=?";args.append(category)
            rows=db.execute("""SELECT r.id,r.nickname,r.version,r.title,r.category,r.description,r.status,r.created,r.reward,r.note,
                (SELECT COUNT(*) FROM bug_screenshots s WHERE s.report=r.id) AS screenshots
                FROM bug_reports r WHERE """+query+" ORDER BY r.id DESC LIMIT 50",args)
            fields=("id","nickname","version","title","category","description","status","created","reward","note","screenshots")
            return jsonify(reports=[dict(zip(fields,row)) for row in rows],role=role)

    @app.post("/desktop/feedback/screenshot")
    def view_screenshot():
        data=payload()
        key,pos=data.get("id"),data.get("pos")
        if type(key) is not int or not 1<=key<2**63 or type(pos) is not int or not 0<=pos<3:
            abort(400)
        with database() as db:
            account,role=identity(db)
            row=db.execute("""SELECT s.data,r.account FROM bug_screenshots s JOIN bug_reports r ON r.id=s.report
                              WHERE s.report=? AND s.pos=?""",(key,pos)).fetchone()
            if not row or (row[1]!=account and role=="player"):
                abort(404)
        return jsonify(image=base64.b64encode(row[0]).decode("ascii"))

    @app.post("/desktop/feedback/moderate")
    def moderate():
        data=payload()
        status,key,expected=data.get("status"),data.get("id"),data.get("expected")
        note=bounded(data,"note",0,1000)
        coins=amount(data.get("reward",0),0)
        if status not in STATUSES or expected not in STATUSES or type(key) is not int or not 1<=key<2**63:
            abort(400)
        if coins and status not in ("accepted","working","fixed"):
            abort(400)
        with database() as db:
            actor,role=identity(db)
            if role=="player":
                abort(403)
            if coins:
                staff(identity,db)
            row=db.execute("SELECT account,reward,status,note FROM bug_reports WHERE id=?",(key,)).fetchone()
            if not row:
                abort(404)
            target,reward,current,old_note=row
            if (current,old_note)==(status,note) and (not coins or reward==coins):
                return jsonify(ok=True)
            if current!=expected or coins and (reward or actor==target or current not in ("accepted","working","fixed")):
                abort(409)
            if coins:
                credit(db,target,coins,"bug_report",f"bug:{key}",f"#{key}",actor)
            db.execute("UPDATE bug_reports SET status=?,reward=?,note=? WHERE id=?",(status,coins or reward,note,key))
            db.execute("INSERT INTO bug_audit VALUES(?,?,?,?,?,?)",(key,actor,status,coins,note,int(time.time())))
        return jsonify(ok=True)
