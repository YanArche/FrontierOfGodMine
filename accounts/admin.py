import os
import time
from flask import abort, jsonify, request

def install(app, database, digest):
    owner_id = os.environ.get("WOIDWATCH_OWNER_ID", "").strip()
    with database() as db:
        db.executescript('''
            CREATE TABLE IF NOT EXISTS staff_roles (
                user_id TEXT PRIMARY KEY, role TEXT NOT NULL CHECK(role IN ('admin','moderator'))
            );
            CREATE TABLE IF NOT EXISTS staff_role_audit (
                actor_id TEXT NOT NULL, target_id TEXT NOT NULL, role TEXT NOT NULL, changed_at INTEGER NOT NULL
            );
        ''')

    def identity(db, wardrobe=False):
        auth = request.headers.get("Authorization", "")
        if not auth.startswith("Bearer "):
            abort(401)
        token = digest(auth[7:])
        if wardrobe:
            ticket = db.execute("SELECT session FROM wardrobe_tickets WHERE ticket=? AND expires>?",
                                (token, time.time())).fetchone()
            if ticket:
                token = ticket[0]
        row = db.execute(
            "SELECT p.id, r.role FROM sessions s JOIN password_users p ON p.name=s.name "
            "LEFT JOIN staff_roles r ON r.user_id=p.id WHERE s.token=? AND s.expires>?",
            (token, time.time()),
        ).fetchone()
        if row is None:
            abort(401)
        if row[0] == owner_id:
            return row[0], "owner"
        return row[0], row[1] or "player"

    def actor(db):
        result = identity(db)
        if result[1] == "player":
            abort(403)
        return result

    @app.post("/desktop/admin/players")
    def players():
        with database() as db:
            _, role = actor(db)
            rows = db.execute(
                "SELECT p.id,p.name,p.created,r.role FROM password_users p "
                "LEFT JOIN staff_roles r ON r.user_id=p.id ORDER BY p.name COLLATE NOCASE"
            ).fetchall()
        return jsonify(role=role, players=[
            dict(id=pid, name=name, created=created, role="owner" if pid == owner_id else assigned or "player")
            for pid, name, created, assigned in rows
        ])

    @app.post("/desktop/admin/role")
    def assign():
        body = request.get_json()
        if not isinstance(body, dict):
            abort(400)
        user_id, role = body.get("id"), body.get("role")
        if not isinstance(user_id,str) or role not in ("admin", "moderator", "player"):
            abort(400)
        with database() as db:
            who, staff = actor(db)
            if staff != "owner" or user_id == owner_id:
                abort(403)
            if not db.execute("SELECT id FROM password_users WHERE id=?", (user_id,)).fetchone():
                abort(404)
            if role == "player":
                db.execute("DELETE FROM staff_roles WHERE user_id=?", (user_id,))
            else:
                db.execute("INSERT INTO staff_roles VALUES (?,?) ON CONFLICT(user_id) DO UPDATE SET role=excluded.role",
                           (user_id, role))
            db.execute("INSERT INTO staff_role_audit VALUES (?,?,?,?)", (who,user_id,role,int(time.time())))
        return jsonify(ok=True)

    return identity
