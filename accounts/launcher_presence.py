"""Short-lived desktop-launcher presence, visible to existing friends only.

This is not Minecraft instance presence. Clock and expiry are server-side.
"""
TTL_SECONDS = 90

def install(db):
    db.execute("""CREATE TABLE IF NOT EXISTS launcher_presence(
        name TEXT PRIMARY KEY, seen INTEGER NOT NULL
    )""")

def heartbeat(db, name):
    db.execute("""INSERT INTO launcher_presence(name, seen) VALUES (?, unixepoch())
        ON CONFLICT(name) DO UPDATE SET seen=excluded.seen
        WHERE excluded.seen-launcher_presence.seen>=10""",(name,))

def online_friends(db, name):
    return [row[0] for row in db.execute("""
        SELECT f.second FROM friends f
        JOIN launcher_presence p ON p.name=f.second
        WHERE f.first=? AND p.seen>unixepoch()-? AND p.seen<=unixepoch()
        ORDER BY f.second
    """,(name, TTL_SECONDS))]
