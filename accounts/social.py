"""Account-scoped social graph with reciprocal friendships and directed blocks."""
import re
import time

from flask import abort, jsonify, request

import launcher_presence


def install(app, database, digest):
    with database() as db:
        launcher_presence.install(db)
        db.executescript("""
            CREATE TABLE IF NOT EXISTS friend_requests(sender TEXT, recipient TEXT,
                PRIMARY KEY(sender,recipient));
            CREATE TABLE IF NOT EXISTS friends(first TEXT, second TEXT, PRIMARY KEY(first,second));
            CREATE TABLE IF NOT EXISTS blocks(owner TEXT, target TEXT, PRIMARY KEY(owner,target));
            CREATE TABLE IF NOT EXISTS friend_messages (
                id INTEGER PRIMARY KEY, first TEXT NOT NULL, second TEXT NOT NULL,
                sender TEXT NOT NULL, body TEXT NOT NULL, sent INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS friend_messages_thread ON friend_messages(first,second,id);
            CREATE INDEX IF NOT EXISTS friend_messages_sender ON friend_messages(first,second,sender,id);
            CREATE TABLE IF NOT EXISTS friend_message_reads (
                owner TEXT NOT NULL, target TEXT NOT NULL, last_id INTEGER NOT NULL,
                PRIMARY KEY(owner,target)
            );
            CREATE TABLE IF NOT EXISTS server_invites(sender TEXT, recipient TEXT, expires INT,
                PRIMARY KEY(sender,recipient));
        """)

    def overview(db, name):
        def column(sql):
            return [row[0] for row in db.execute(sql,(name,))]
        return jsonify(
            friends=column("SELECT second FROM friends WHERE first=? ORDER BY second"),
            launcherOnline=launcher_presence.online_friends(db,name),
            unread=dict(db.execute("""
                SELECT f.second, COUNT(m.id)
                FROM friends f
                LEFT JOIN friend_message_reads r ON r.owner=f.first AND r.target=f.second
                JOIN friend_messages m ON m.first=min(f.first,f.second)
                       AND m.second=max(f.first,f.second) AND m.sender=f.second
                       AND m.id>coalesce(r.last_id,0)
                WHERE f.first=? GROUP BY f.second
            """,(name,))),
            incoming=column("SELECT sender FROM friend_requests WHERE recipient=? ORDER BY sender"),
            outgoing=column("SELECT recipient FROM friend_requests WHERE sender=? ORDER BY recipient"),
            blocked=column("SELECT target FROM blocks WHERE owner=? ORDER BY target"),
            invites=column("SELECT sender FROM server_invites WHERE recipient=? AND expires>unixepoch() ORDER BY sender"),
            sent=column("SELECT recipient FROM server_invites WHERE sender=? AND expires>unixepoch() ORDER BY recipient"),
        )

    @app.post("/desktop/social")
    def social():
        header=request.headers.get("Authorization","")
        if not header.startswith("Bearer "):
            abort(401)
        data=request.get_json()
        if not isinstance(data,dict):
            abort(400)
        action=data.get("op","view")
        with database() as db:
            key=digest(header[7:])
            scoped=db.execute("SELECT session FROM wardrobe_tickets WHERE ticket=? AND expires>?",(key,time.time())).fetchone()
            if scoped:
                key=scoped[0]
            user=db.execute("SELECT name FROM sessions JOIN password_users USING(name) WHERE token=? AND expires>?",
                            (key,time.time())).fetchone()
            if not user:
                abort(401)
            name=user[0]
            if action=="launcher_heartbeat":
                if scoped:
                    abort(403)
                launcher_presence.heartbeat(db,name)
                return jsonify(ttlSeconds=launcher_presence.TTL_SECONDS)
            if action=="view":
                return overview(db,name)
            target=data.get("target")
            if not isinstance(target,str) or not re.fullmatch(r"[a-zA-Z0-9_]{3,16}",target):
                abort(400)
            person=db.execute("SELECT name FROM password_users WHERE name=?",(target,)).fetchone()
            if not person or name==person[0]:
                abort(404)
            target=person[0]
            pair=(name,target,target,name)
            blocked=db.execute("SELECT 1 FROM blocks WHERE (owner=? AND target=?) OR (owner=? AND target=?)",pair).fetchone()
            friend=db.execute("SELECT 1 FROM friends WHERE first=? AND second=?",(name,target)).fetchone()
            if action in ("messages","message","read"):
                if not friend or blocked:
                    abort(403)
                first,second=sorted((name,target))
                if action=="read":
                    last=data.get("through")
                    if type(last) is not int or not 1<=last<=9223372036854775807:
                        abort(400)
                    exists=db.execute("SELECT 1 FROM friend_messages WHERE first=? AND second=? AND id=?",
                                      (first,second,last)).fetchone()
                    if not exists:
                        abort(400)
                    db.execute("""
                        INSERT INTO friend_message_reads(owner,target,last_id) VALUES(?,?,?)
                        ON CONFLICT(owner,target) DO UPDATE SET last_id=max(last_id,excluded.last_id)
                    """,(name,target,last))
                    return overview(db,name)
                if action=="message":
                    body=data.get("body")
                    if not isinstance(body,str) or not 1<=len(body.strip())<=500 or any(ord(c)<32 for c in body):
                        abort(400)
                    db.execute("INSERT INTO friend_messages(first,second,sender,body,sent) VALUES(?,?,?,?,?)",
                               (first,second,name,body.strip(),int(time.time())))
                before=data.get("before") if action=="messages" else None
                if before is not None and (type(before) is not int or not 1<=before<=9223372036854775807):
                    abort(400)
                filters=" AND id<?" if before is not None else ""
                parameters=(first,second,before) if before is not None else (first,second)
                rows=db.execute(
                    "SELECT id,sender,body,sent FROM friend_messages WHERE first=? AND second=?"
                    +filters+" ORDER BY id DESC LIMIT 101",
                    parameters,
                ).fetchall()
                has_more=len(rows)>100
                return jsonify(hasMore=has_more,messages=[dict(id=i,sender=a,body=b,sent=c)
                                                        for i,a,b,c in reversed(rows[:100])])
            if action in ("request","accept","invite") and blocked:
                abort(403)
            if action=="request":
                if not friend:
                    db.execute("INSERT OR IGNORE INTO friend_requests VALUES(?,?)",(name,target))
            elif action=="accept":
                if not db.execute("SELECT 1 FROM friend_requests WHERE sender=? AND recipient=?",(target,name)).fetchone():
                    abort(409)
                db.executemany("INSERT OR IGNORE INTO friends VALUES(?,?)",[(name,target),(target,name)])
                db.execute("DELETE FROM friend_requests WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?)",pair)
            elif action in ("decline","cancel"):
                db.execute("DELETE FROM friend_requests WHERE sender=? AND recipient=?",
                           (target,name) if action=="decline" else (name,target))
            elif action in ("remove","block"):
                if action=="block":
                    db.execute("INSERT OR IGNORE INTO blocks VALUES(?,?)",(name,target))
                db.execute("DELETE FROM friends WHERE (first=? AND second=?) OR (first=? AND second=?)",pair)
                db.execute("DELETE FROM friend_requests WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?)",pair)
                db.execute("DELETE FROM server_invites WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?)",pair)
            elif action=="unblock":
                db.execute("DELETE FROM blocks WHERE owner=? AND target=?",(name,target))
            elif action=="invite":
                if not friend:
                    abort(403)
                db.execute("DELETE FROM server_invites WHERE expires<=unixepoch()")
                db.execute("INSERT OR REPLACE INTO server_invites VALUES(?,?,?)",(name,target,int(time.time())+86400))
            elif action in ("revoke","dismiss"):
                db.execute("DELETE FROM server_invites WHERE sender=? AND recipient=?",
                           (name,target) if action=="revoke" else (target,name))
            else:
                abort(400)
            return overview(db,name)
