"""Authenticated, bounded transport for integrated Minecraft worlds."""

import base64
import binascii
from dataclasses import dataclass, field
import re
import secrets
import threading
import time

from flask import abort, jsonify, request

LEASE = 30
PACKET = 36 * 1024
QUEUE = 1024 * 1024
MAX_WORLDS = 12
MAX_GUESTS = 4


@dataclass
class Tunnel:
    guest: str
    touched: float
    to_host: bytearray = field(default_factory=bytearray)
    to_guest: bytearray = field(default_factory=bytearray)
    host_seq: int = 0
    guest_seq: int = 0


@dataclass
class World:
    identifier: str
    owner: str
    touched: float
    invited: set = field(default_factory=set)
    tunnels: dict = field(default_factory=dict)


def install(app, database, digest):
    # Waitress shares this state across threads in one process. A restart drops
    # every lease and connection. World files remain entirely on the host.
    worlds = {}
    lock = threading.Lock()

    def account(db, now):
        header = request.headers.get("Authorization", "")
        if not header.startswith("Bearer ") or len(header) > 136:
            abort(401)
        key = digest(header[7:])
        user = db.execute("""
            SELECT sessions.name FROM sessions JOIN password_users USING(name)
            WHERE sessions.expires>? AND (sessions.token=? OR sessions.token IN (
                SELECT session FROM wardrobe_tickets WHERE ticket=? AND expires>?
            ))
        """, (now, key, key, now)).fetchone()
        if not user:
            abort(401)
        return user[0]

    def friends(db, host, guest):
        return db.execute("""
            SELECT 1 FROM friends WHERE first=? AND second=? AND NOT EXISTS (
                SELECT 1 FROM blocks WHERE owner=? AND target=? OR owner=? AND target=?
            )
        """, (host, guest, host, guest, guest, host)).fetchone() is not None

    def overview(db, player):
        owned = next((world for world in worlds.values() if world.owner == player), None)
        invitations = [
            {"world": world.identifier, "owner": world.owner}
            for world in worlds.values()
            if player in world.invited and friends(db, world.owner, player)
        ]
        return jsonify(owned=owned.identifier if owned else None,
                       granted=sorted(owned.invited) if owned else [],
                       invitations=invitations)

    @app.post("/desktop/worlds")
    def relay_worlds():
        data = request.get_json()
        if not isinstance(data, dict):
            abort(400)
        op = data.get("op", "view")
        if not isinstance(op, str):
            abort(400)
        with database() as db, lock:
            now = time.time()
            player = account(db, now)
            for key, world in list(worlds.items()):
                if now - world.touched > LEASE:
                    del worlds[key]
                    continue
                for identifier, tunnel in list(world.tunnels.items()):
                    if now - tunnel.touched > LEASE:
                        del world.tunnels[identifier]

            if op == "view":
                return overview(db, player)
            if op == "open":
                if any(world.owner == player for world in worlds.values()):
                    abort(409)
                if len(worlds) >= MAX_WORLDS:
                    abort(429)
                identifier = secrets.token_urlsafe(18)
                worlds[identifier] = World(identifier, player, now)
                return jsonify(world=identifier)

            identifier = data.get("world")
            if not isinstance(identifier, str):
                abort(400)
            world = worlds.get(identifier)
            if world is None:
                abort(410)
            hosting = world.owner == player
            if op in ("close", "invite", "revoke", "pairs", "verify") and not hosting:
                abort(403)
            if op == "close":
                del worlds[identifier]
                return jsonify(ok=True)
            if op in ("invite", "revoke"):
                target = data.get("target")
                if not isinstance(target, str) or not re.fullmatch(r"[A-Za-z0-9_]{3,16}", target):
                    abort(400)
                row = db.execute("SELECT name FROM password_users WHERE name=?", (target,)).fetchone()
                if not row or row[0] == player:
                    abort(404)
                guest = row[0]
                if op == "invite":
                    if not friends(db, player, guest):
                        abort(403)
                    if guest not in world.invited and len(world.invited) >= 32:
                        abort(429)
                    world.invited.add(guest)
                else:
                    world.invited.discard(guest)
                    for key, tunnel in list(world.tunnels.items()):
                        if tunnel.guest == guest:
                            del world.tunnels[key]
                return overview(db, player)
            if op == "pairs":
                world.touched = now
                for key, tunnel in list(world.tunnels.items()):
                    if not friends(db, player, tunnel.guest):
                        del world.tunnels[key]
                return jsonify(pairs=list(world.tunnels))
            if op == "verify":
                guest, challenge = data.get("target"), data.get("challenge")
                if (not isinstance(guest, str) or
                    not isinstance(challenge, str) or not re.fullmatch(r"-?[0-9a-f]{1,40}", challenge)):
                    abort(400)
                if guest not in world.invited or not friends(db, player, guest):
                    abort(403)
                if not any(tunnel.guest == guest for tunnel in world.tunnels.values()):
                    abort(403)
                row = db.execute("""
                    SELECT game_tickets.profile, sessions.name FROM game_joins
                    JOIN game_tickets ON game_tickets.token=game_joins.ticket
                    JOIN sessions ON sessions.token=game_tickets.session
                    WHERE challenge=? AND game_joins.name=? AND game_joins.expires>?
                    AND game_tickets.expires>? AND sessions.expires>?
                """, (challenge, guest, now, now, now)).fetchone()
                if not row:
                    abort(403)
                db.execute("DELETE FROM game_joins WHERE challenge=? AND name=?", (challenge, guest))
                return jsonify(id=row[0], name=row[1])
            if op == "join":
                if player not in world.invited or not friends(db, world.owner, player):
                    abort(403)
                if any(tunnel.guest == player for tunnel in world.tunnels.values()):
                    abort(409)
                if len(world.tunnels) >= MAX_GUESTS:
                    abort(429)
                pair = secrets.token_urlsafe(18)
                world.tunnels[pair] = Tunnel(player, now)
                return jsonify(pair=pair)

            pair = data.get("pair")
            if not isinstance(pair, str):
                abort(400)
            tunnel = world.tunnels.get(pair)
            if tunnel is None:
                abort(410)
            if not (hosting or player == tunnel.guest):
                abort(403)
            if op == "leave":
                del world.tunnels[pair]
                return jsonify(ok=True)
            if op != "exchange":
                abort(400)
            if not friends(db, world.owner, tunnel.guest):
                del world.tunnels[pair]
                abort(410)
            encoded, seq = data.get("bytes"), data.get("seq")
            if not isinstance(encoded, str) or len(encoded) > PACKET * 4 // 3 or type(seq) is not int:
                abort(400)
            try:
                payload = base64.b64decode(encoded, validate=True)
            except (ValueError, binascii.Error):
                abort(400)
            if hosting:
                incoming, outgoing = tunnel.to_host, tunnel.to_guest
                position = "host_seq"
            else:
                incoming, outgoing = tunnel.to_guest, tunnel.to_host
                position = "guest_seq"
            if seq != getattr(tunnel, position):
                abort(409)
            if len(outgoing) + len(payload) > QUEUE:
                del world.tunnels[pair]
                abort(429)
            setattr(tunnel, position, seq + 1)
            if not hosting:
                tunnel.touched = now
            outgoing.extend(payload)
            chunk = incoming[:PACKET]
            del incoming[:len(chunk)]
            return jsonify(bytes=base64.b64encode(chunk).decode("ascii"))
