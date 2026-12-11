"""Exercise the tagged Friends API -> Conversations -> tagged Friends -> Conversations on disposable SQLite."""
import os
import secrets
import sqlite3
from contextlib import closing
import subprocess
import sys
import tempfile
import time
from pathlib import Path

def worker(which, accounts, sqlite):
    os.environ["WOIDWATCH_DATABASE"]=str(Path(sqlite).resolve())
    sys.path.insert(0,str(Path(accounts).resolve()))
    from service import app, database, digest
    app.config["GAME_READY"]=lambda:True
    c=app.test_client()
    tokens={"AmberQA":os.environ["QA_AMBER"],"BerylQA":os.environ["QA_BERYL"]}
    def call(name,op="view",target="",**extra):
        r=c.post("/desktop/social",json={"op":op,"target":target,**extra},
                 headers={"Authorization":"Bearer "+tokens[name]})
        assert r.status_code==200,(which,op,r.status_code)
        return r.get_json()
    if which=="seed":
        with database() as db:
            for i,(name,token) in enumerate(tokens.items()):
                db.execute("INSERT INTO password_users VALUES(?,?,?,?)",(f"qa{i}",name,"unused",1))
                db.execute("INSERT INTO sessions VALUES(?,?,?)",(digest(token),name,time.time()+900))
        call("AmberQA","request","BerylQA")
        call("BerylQA","accept","AmberQA")
        call("AmberQA","invite","BerylQA")
        for i in range(103):
            call("AmberQA","message","BerylQA",body=f"Friends original {i:03d}")
    elif which=="upgrade":
        assert call("BerylQA")["unread"]=={"AmberQA":103}
        rows=call("BerylQA","messages","AmberQA")
        assert rows["hasMore"] and len(rows["messages"])==100
        assert [x["body"] for x in call("BerylQA","messages","AmberQA",before=rows["messages"][0]["id"])["messages"]]==[f"Friends original {i:03d}" for i in range(3)]
        assert call("BerylQA","read","AmberQA",through=rows["messages"][-2]["id"])["unread"]=={"AmberQA":1}
        call("BerylQA","message","AmberQA",body="Candidate writes before rollback")
    elif which=="rollback":
        assert call("BerylQA")["friends"]==["AmberQA"]
        assert call("BerylQA")["invites"]==["AmberQA"]
        latest=call("AmberQA","messages","BerylQA")["messages"]
        assert latest[-1]["body"]=="Candidate writes before rollback"
        call("BerylQA","message","AmberQA",body="Previous release writes after rollback")
    else:
        expected=["Candidate writes before rollback","Previous release writes after rollback"]
        assert [x["body"] for x in call("BerylQA","messages","AmberQA")["messages"]][-2:]==expected
        assert call("BerylQA")["unread"]=={"AmberQA":1}
        assert call("AmberQA")["unread"]=={"BerylQA":2}
    print("PASS",which)

if __name__=="__main__":
    if len(sys.argv)>1 and sys.argv[1]=="--worker":
        worker(*sys.argv[2:])
    else:
        old=Path(sys.argv[1]).resolve()/"accounts"
        candidate=Path(__file__).resolve().parents[1]/"accounts"
        with tempfile.TemporaryDirectory(prefix="frontier-conversation-rollback-") as tmp:
            db=Path(tmp)/"only-qa.sqlite"
            env=dict(os.environ,WOIDWATCH_COOKIE_KEY=secrets.token_urlsafe(48),
                     QA_AMBER=secrets.token_urlsafe(44),QA_BERYL=secrets.token_urlsafe(44))
            for which,app in [("seed",old),("upgrade",candidate),("rollback",old),("reopen",candidate)]:
                subprocess.run([sys.executable,__file__,"--worker",which,str(app),str(db)],env=env,check=True)
            with closing(sqlite3.connect(db)) as conn:
                assert conn.execute("PRAGMA integrity_check").fetchone()==("ok",)
            print("PASS old -> new -> old -> new, using only temporary SQLite")
