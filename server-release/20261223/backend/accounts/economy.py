"""Single account ledger. The caller's database transaction also commits the business operation."""
import json
import re
import os
from wardrobe_policy_2026 import winter_active
import secrets
import time
from flask import abort, jsonify, request

ACHIEVEMENTS = {
    "frontier:first_steps_reward": 1,
    "minecraft:nether/all_effects": 5,
    "minecraft:adventure/adventuring_time": 3,
    "minecraft:husbandry/balanced_diet": 3,
}
MAX_GRANT = 10_000
CONTEST_OBJECTIVES = frozenset({
    "minecraft:oak_log", "minecraft:spruce_log", "minecraft:birch_log",
    "minecraft:coal_ore", "minecraft:copper_ore",
    "minecraft:zombie", "minecraft:skeleton", "minecraft:spider", "fish",
})
UUID_PATTERN = r"[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}"


def contest_payouts(competitors):
    if competitors >= 12:
        return (7, 4, 2)
    if competitors >= 8:
        return (5, 2)
    return (3,)


def payload():
    data = request.get_json()
    if not isinstance(data, dict):
        abort(400)
    return data


def staff(identity, db):
    account, role = identity(db)
    if role not in ("owner", "admin"):
        abort(403)
    return account


def amount(value, minimum=1):
    if type(value) is not int or not minimum <= value <= MAX_GRANT:
        abort(400)
    return value


def operation(value):
    if not isinstance(value, str) or not re.fullmatch(r"[a-zA-Z0-9_-]{16,80}", value):
        abort(400)
    return value


def install(app, database, digest, identity, *, winter_clock=time.time):
    season=os.environ.get("WW_ECONOMY_WINTER_2026")=="1"
    with database() as db:
        db.executescript("""
            CREATE TABLE IF NOT EXISTS coin_ledger (
                id INTEGER PRIMARY KEY, account TEXT NOT NULL, amount INTEGER NOT NULL,
                source TEXT NOT NULL, op TEXT NOT NULL UNIQUE, note TEXT NOT NULL,
                actor TEXT, created INTEGER NOT NULL);
            CREATE INDEX IF NOT EXISTS coin_ledger_account ON coin_ledger(account,id);
            CREATE TABLE IF NOT EXISTS active_clock (account TEXT PRIMARY KEY, seconds INTEGER NOT NULL);
            CREATE TABLE IF NOT EXISTS activity_receipts (op TEXT PRIMARY KEY, account TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS contest_receipts (round_id TEXT PRIMARY KEY, result TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS coin_promos (
                id INTEGER PRIMARY KEY, hash TEXT NOT NULL UNIQUE, reward INTEGER NOT NULL,
                expires INTEGER NOT NULL, capacity INTEGER NOT NULL, actor TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS coin_redemptions (
                promo INTEGER NOT NULL, account TEXT NOT NULL, PRIMARY KEY(promo, account));
        """)

    def credit(db, account, coins, source, op, note="", actor=None):
        row = db.execute("SELECT account,amount,source,note,actor FROM coin_ledger WHERE op=?", (op,)).fetchone()
        if row:
            if row != (account,coins,source,note,actor):
                abort(409)
            return
        db.execute("INSERT INTO coin_ledger(account,amount,source,op,note,actor,created) VALUES(?,?,?,?,?,?,?)",
                   (account,coins,source,op,note,actor,int(time.time())))

    @app.post("/desktop/coins/history")
    def history():
        data=payload()
        before=data.get("before", 2**63-1)
        if type(before) is not int or not 1<=before<=2**63-1:
            abort(400)
        with database() as db:
            account,_=identity(db, wardrobe=True)
            balance=db.execute("SELECT COALESCE(SUM(amount),0) FROM coin_ledger WHERE account=?",(account,)).fetchone()[0]
            rows=db.execute("SELECT id,amount,source,note,created FROM coin_ledger WHERE account=? AND id<? ORDER BY id DESC LIMIT 100",
                            (account,before)).fetchall()
            active=db.execute("SELECT seconds FROM active_clock WHERE account=?",(account,)).fetchone()
        return jsonify(balance=balance,active_seconds=active[0] if active else 0,
                       operations=[dict(id=i,amount=a,source=s,note=n,created=t) for i,a,s,n,t in rows])

    @app.post("/desktop/coins/grant")
    def grant():
        data=payload()
        coins=amount(data.get("amount"))
        op=operation(data.get("op"))
        name,note=data.get("name"),data.get("note")
        if not isinstance(name,str) or not isinstance(note,str) or not 1<=len(note.strip())<=200:
            abort(400)
        with database() as db:
            actor=staff(identity,db)
            row=db.execute("SELECT id FROM password_users WHERE name=?",(name,)).fetchone()
            if not row:
                abort(404)
            credit(db,row[0],coins,"staff","staff:"+actor+":"+op,note.strip(),actor)
        return jsonify(ok=True)

    @app.post("/desktop/coins/promo/create")
    def create_promo():
        data=payload()
        coins=amount(data.get("amount"))
        capacity=data.get("uses")
        lifetime=data.get("hours")
        if type(capacity) is not int or not 1<=capacity<=10000 or type(lifetime) is not int or not 1<=lifetime<=8760:
            abort(400)
        with database() as db:
            actor=staff(identity,db)
            code=secrets.token_urlsafe(18)
            db.execute("INSERT INTO coin_promos(hash,reward,expires,capacity,actor) VALUES(?,?,?,?,?)",
                       (digest(code),coins,int(time.time())+lifetime*3600,capacity,actor))
        return jsonify(code=code)

    @app.post("/desktop/coins/promo/redeem")
    def redeem():
        code=payload().get("code")
        if not isinstance(code,str) or not re.fullmatch(r"[A-Za-z0-9_-]{24}",code.strip()):
            abort(400)
        with database() as db:
            account,_=identity(db, wardrobe=True)
            row=db.execute("SELECT id,reward,capacity FROM coin_promos WHERE hash=? AND expires>?",
                           (digest(code.strip()),time.time())).fetchone()
            if not row:
                abort(404)
            promo,coins,capacity=row
            if db.execute("SELECT 1 FROM coin_redemptions WHERE promo=? AND account=?",(promo,account)).fetchone():
                abort(409)
            if db.execute("SELECT COUNT(*) FROM coin_redemptions WHERE promo=?",(promo,)).fetchone()[0]>=capacity:
                abort(409)
            db.execute("INSERT INTO coin_redemptions VALUES(?,?)",(promo,account))
            credit(db,account,coins,"promo",f"promo:{promo}:{account}",f"#{promo}")
        return jsonify(ok=True)

    def contest_round(data):
        round_id, objective = data.get("round"), data.get("objective")
        competitors, winners = data.get("competitors"), data.get("winners")
        if (not isinstance(round_id, str) or not re.fullmatch(UUID_PATTERN, round_id)
            or data.get("op") != round_id
            or not isinstance(objective, str) or objective not in CONTEST_OBJECTIVES
            or type(competitors) is not int or not 1 <= competitors <= 1000
            or not isinstance(winners, list)):
            abort(400)
        payouts = contest_payouts(competitors)
        if (len(winners) != len(payouts)
            or any(not isinstance(player, str) or not re.fullmatch(UUID_PATTERN, player) for player in winners)
            or len(set(winners)) != len(winners)):
            abort(400)
        result = json.dumps([objective, competitors, winners], separators=(",", ":"))
        with database() as db:
            # Write first: SQLite serializes competing deliveries. Receipt and all
            # prizes commit together, or all roll back, as a single transaction.
            saved = db.execute("INSERT OR IGNORE INTO contest_receipts VALUES(?,?)", (round_id, result))
            if not saved.rowcount:
                if db.execute("SELECT result FROM contest_receipts WHERE round_id=?", (round_id,)).fetchone() != (result,):
                    abort(409)
                return jsonify(ok=True)
            for place, (player, coins) in enumerate(zip(winners, payouts), 1):
                if not db.execute("SELECT 1 FROM password_users WHERE id=?", (player,)).fetchone():
                    abort(404)
                credit(db, player, coins, "contest", f"contest:{round_id}:{place}", f"{objective} #{place}")
        return jsonify(ok=True)

    @app.post("/internal/economy")
    def game_event():
        expected=app.config.get("ECONOMY_TOKEN","")
        provided=request.headers.get("Authorization","").removeprefix("Bearer ")
        if request.remote_addr not in ("127.0.0.1","::1") or not expected or not provided.isascii() or not secrets.compare_digest(provided,expected):
            abort(403)
        data=payload()
        if data.get("kind") == "contest":
            return contest_round(data)
        player=data.get("account")
        if not isinstance(player,str) or not re.fullmatch(r"[0-9a-f-]{36}",player):
            abort(400)
        with database() as db:
            if not db.execute("SELECT 1 FROM password_users WHERE id=?",(player,)).fetchone():
                abort(404)
            if data.get("kind")=="activity":
                seconds=data.get("seconds")
                if type(seconds) is not int or not 1<=seconds<=30:
                    abort(400)
                op=operation(data.get("op"))
                # Timestamped samples come only from the authenticated loopback game bridge.
                # Old/outbox payloads without timestamps remain 1x, never retrospectively doubled.
                epochs=data.get("sample_epochs")
                if epochs is not None:
                    if (not isinstance(epochs,list) or len(epochs)!=seconds or
                        any(type(x) is not int or x<0 or x>int(winter_clock())+5 for x in epochs) or
                        len(set(epochs))!=len(epochs) or epochs!=sorted(epochs)):
                        abort(400)
                weighted=seconds+sum(1 for x in epochs or [] if season and winter_active(x))
                receipt=db.execute("INSERT OR IGNORE INTO activity_receipts VALUES(?,?)",(op,player))
                if receipt.rowcount:
                    row=db.execute("SELECT seconds FROM active_clock WHERE account=?",(player,)).fetchone()
                    coins,remainder=divmod((row[0] if row else 0)+weighted,3600)
                    db.execute("INSERT INTO active_clock VALUES(?,?) ON CONFLICT(account) DO UPDATE SET seconds=excluded.seconds",
                               (player,remainder))
                    if coins:
                        credit(db,player,coins,"activity","activity:"+op)
            elif data.get("kind")=="advancement":
                key=data.get("key")
                if not isinstance(key,str) or key not in ACHIEVEMENTS:
                    abort(400)
                credit(db,player,ACHIEVEMENTS[key],"advancement",f"advancement:{player}:{key}",key)
            else:
                abort(400)
        return jsonify(ok=True)

    return credit
