import base64
import binascii
import io
import json
import os
from pathlib import Path
from wardrobe_policy_2026 import (WINTER_START_UTC, WINTER_END_UTC, TRAVELER_PARTS, BUNDLE_DISCOUNT, bundle_total, individual_price, winter_active)
import time
import secrets
from flask import abort, jsonify, request
from PIL import Image, UnidentifiedImageError

CATALOG = {
    "pathfinder": ("title", "Следопыт"),
    "mechanic": ("title", "Механик"),
    "keeper": ("title", "Хранитель"),
    "angler": ("title", "Рыбак"),
    "farmer": ("title", "Земледелец"),
    "wanderer": ("title", "Странник"),
    "amethyst": ("accessory", "Аметистовая брошь"),
    "copper": ("accessory", "Медная брошь"),
    "hood": ("hat", "Голубо-белая кепка"),
    "mushroom": ("hat", "Грибная шляпа"),
    "top_hat": ("hat", "Цилиндр"),
    "cape_1": ("cape", "Янтарный плащ"),
    "cape_2": ("cape", "Бирюзовый плащ"),
    "cape_3": ("cape", "Плащ ночного неба"),
    "cape_4": ("cape", "Алый плащ"),
}
PRICES = {"cape_2": 1, "top_hat": 3, "cape_4": 5}
LEGACY_SLOTS = ("title", "accessory", "hat", "cape")
VISUAL_SLOTS = ("face", "torso", "legs", "feet", "hands")
SLOTS = LEGACY_SLOTS + VISUAL_SLOTS
V2_SCHEMA = "frontier.wardrobe.catalog/2"
BUNDLE_SUBTOTAL, BUNDLE_PRICE = bundle_total(value for value, rarity in TRAVELER_PARTS.values())
BUNDLE_ITEMS = {"face": ("glasses", "Очки"), "torso": ("jacket", "Жакет"),
                "legs": ("pants", "Штаны"), "feet": ("boots", "Ботинки")}
BUNDLES = {
    key: {"label": label, "price": BUNDLE_PRICE, "rarity": "mythic",
          "subtotal": BUNDLE_SUBTOTAL, "discountPercent": BUNDLE_DISCOUNT,
          "partPrices": {slot: spec[0] for slot, spec in TRAVELER_PARTS.items()},
          "pieces": {slot: f"{key}_{spec[0]}" for slot, spec in BUNDLE_ITEMS.items()}}
    for key, label in (("traveler_worlds", "Путешественник по мирам"),
                       ("traveler_realities", "Путешественник по реальностям"))
}
BUNDLE_PIECES = frozenset(piece for bundle in BUNDLES.values() for piece in bundle["pieces"].values())

WINTER_OUTFIT = {"winter_hat": ("hat", "Новогодняя шапка"), "candy_cane_back": ("cape", "Карамельная трость")}


def known_catalog():
    path = Path(__file__).with_name("wardrobe_catalog_v2.json")
    if not path.is_file() and os.environ.get("WW_WARDROBE_CATALOG_V2") != "1":
        return {}
    raw = json.loads(path.read_text(encoding="utf-8"))
    if raw.get("schema") != V2_SCHEMA or len(raw.get("items", {})) != 124:
        raise RuntimeError("invalid wardrobe V2 catalog")
    return raw["items"]


def offered_ids(known):
    if os.environ.get("WW_WARDROBE_CATALOG_V2") != "1":
        return frozenset()
    config = os.environ.get("WW_WARDROBE_V2_OFFER_IDS", "")
    if not config.strip():
        return frozenset()
    selected = [name.strip() for name in config.split(",")]
    if not set(selected) <= {"bone_wings","copper_elytra","frost_mittens","reed_hat"}:
        raise RuntimeError("offer outside owner-approved release scope")
    if len(set(selected)) != len(selected) or any(
        name not in known or name in CATALOG or known[name].get("legacy", False) for name in selected
    ):
        raise RuntimeError("invalid explicitly approved wardrobe offers")
    return frozenset(selected)

def skin_png(value):
    if not isinstance(value, str) or len(value) > 48000:
        abort(400)
    if not value:
        return ""
    try:
        with Image.open(io.BytesIO(base64.b64decode(value, validate=True))) as image:
            if image.format != "PNG" or image.size != (64, 64) or image.is_animated:
                abort(400)
            output = io.BytesIO()
            image.convert("RGBA").save(output, format="PNG")
            return base64.b64encode(output.getvalue()).decode("ascii")
    except (ValueError, OSError, binascii.Error, Image.DecompressionBombError):
        abort(400)

def install(app, database, digest, identity, credit, *, winter_clock=time.time):
    v2 = known_catalog()
    enabled = os.environ.get("WW_WARDROBE_CATALOG_V2") == "1"
    offered = offered_ids(v2)
    catalog = {key: (value["slot"], value["label"]) for key, value in v2.items()} | CATALOG
    prices = {key: value["price"] for key, value in v2.items() if key not in CATALOG} | PRICES
    rarities = {key: value["rarity"] for key, value in v2.items()}
    # Existing legacy price/entitlements are immutable in this release.
    if os.environ.get("WW_WARDROBE_PRICE_CURVE_2026") == "1":
        raise RuntimeError("legacy repricing not authorized")
    if BUNDLE_PIECES & set(catalog) or set(BUNDLES) & set(catalog):
        raise RuntimeError("wardrobe bundle catalog collision")
    bundle_sales = enabled and os.environ.get("WW_WARDROBE_BUNDLES_V1") == "1"
    if set(WINTER_OUTFIT) & set(catalog):
        raise RuntimeError("winter wardrobe catalog collision")
    winter_enabled = enabled and os.environ.get("WW_WARDROBE_WINTER_FREE_2026") == "1"
    catalog.update(WINTER_OUTFIT)
    rarities.update({key:"free" for key in WINTER_OUTFIT})
    for bundle in BUNDLES.values():
        for slot, piece in bundle["pieces"].items():
            catalog[piece] = (slot, f"{BUNDLE_ITEMS[slot][1]} · {bundle['label']}")
            rarities[piece] = TRAVELER_PARTS[slot][1]
    with database() as db:
        db.executescript("""
            CREATE TABLE IF NOT EXISTS wardrobes(name TEXT COLLATE NOCASE PRIMARY KEY, data TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS wardrobe_tickets(ticket TEXT PRIMARY KEY, session TEXT NOT NULL, expires INT NOT NULL);
        """)

    def owner(db, ticket_ok=True):
        header = request.headers.get("Authorization", "")
        if not header.startswith("Bearer "):
            abort(401)
        key = digest(header[7:])
        if ticket_ok:
            ticket = db.execute("SELECT session FROM wardrobe_tickets WHERE ticket=? AND expires>?", (key,time.time())).fetchone()
            if ticket:
                key = ticket[0]
        user = db.execute("SELECT name FROM sessions WHERE token=? AND expires>?", (key,time.time())).fetchone()
        if not user:
            abort(401)
        return user[0], key

    def read(db, name):
        row = db.execute("SELECT data FROM wardrobes WHERE name=?", (name,)).fetchone()
        state = dict.fromkeys(SLOTS, "") | dict(skin="", owned=[], sets={})
        if row:
            state.update(json.loads(row[0]))
        return state

    @app.post("/desktop/wardrobe/ticket")
    def wardrobe_ticket():
        with database() as db:
            _, session = owner(db, False)
            token = secrets.token_urlsafe(32)
            db.execute("DELETE FROM wardrobe_tickets WHERE expires<=?", (time.time(),))
            db.execute("INSERT INTO wardrobe_tickets VALUES(?,?,?)", (digest(token),session,time.time()+21600))
        return jsonify(ticket=token)

    @app.get("/wardrobe/player/<name>")
    def worn(name):
        with database() as db:
            owner(db)
            if not db.execute("SELECT name FROM password_users WHERE name=? UNION SELECT name FROM users WHERE name=?", (name,name)).fetchone():
                return jsonify(member=False)
            state = read(db, name)
        return jsonify(member=True, skin=state["skin"], accessory=state["accessory"],
                       hat=state["hat"], cape=state["cape"],
                       title=catalog.get(state["title"], ("title", ""))[1],
                       **{slot: state[slot] for slot in VISUAL_SLOTS})

    @app.post("/desktop/wardrobe")
    def wardrobe():
        data = request.get_json()
        if not isinstance(data, dict):
            abort(400)
        op = data.get("op", "view")
        modern = enabled and bool(v2) and type(data.get("catalogVersion")) is int and data["catalogVersion"] == 2
        with database() as db:
            name, _ = owner(db)
            state = read(db, name)
            winter_visible = winter_enabled and winter_active(winter_clock())
            winter_now = set(WINTER_OUTFIT) if winter_visible else set()
            winter_owned = set(state["owned"]) & set(WINTER_OUTFIT)
            visible_ids = (set(CATALOG) | offered | winter_now |
                           (set(state["owned"]) & (set(v2) | BUNDLE_PIECES | set(WINTER_OUTFIT)))) if modern else set(CATALOG) | winter_owned
            visible = {key: value for key, value in catalog.items() if key in visible_ids}
            visible_prices = {key: prices.get(key, 0) for key in visible}
            item = data.get("item","")
            if op == "buyBundle":
                if not modern or not bundle_sales or not isinstance(item, str) or item not in BUNDLES:
                    abort(400)
                bundle = BUNDLES[item]
                price = bundle["price"]
                if type(data.get("price")) is not int or data["price"] != price:
                    abort(409)
                pieces = tuple(bundle["pieces"].values())
                owned = set(state["owned"])
                if not set(pieces).issubset(owned):
                    account, _ = identity(db, wardrobe=True)
                    balance = db.execute("SELECT COALESCE(SUM(amount),0) FROM coin_ledger WHERE account=?",
                                         (account,)).fetchone()[0]
                    if balance < price:
                        abort(422)
                    credit(db, account, -price, "cosmetic_bundle", f"cosmetic_bundle:{account}:{item}", bundle["label"])
                    state["owned"].extend(piece for piece in pieces if piece not in owned)
            elif op in ("claim","buy","equip"):
                if not isinstance(item,str) or item not in visible:
                    abort(400)
                if op in ("claim","buy"):
                    if item in WINTER_OUTFIT and (op != "claim" or not modern or not winter_visible):
                        abort(400)
                    if item in BUNDLE_PIECES:
                        abort(400)
                    if item not in state["owned"]:
                        if item not in CATALOG and item not in offered and item not in winter_now:
                            abort(400)
                        price = prices.get(item, 0)
                        if price:
                            if op != "buy" or type(data.get("price")) is not int or data["price"] != price:
                                abort(409)
                            account, _ = identity(db, wardrobe=True)
                            balance = db.execute("SELECT COALESCE(SUM(amount),0) FROM coin_ledger WHERE account=?",
                                                 (account,)).fetchone()[0]
                            if balance < price:
                                abort(422)
                            credit(db,account,-price,"cosmetic",f"cosmetic:{account}:{item}",catalog[item][1])
                        state["owned"].append(item)
                else:
                    if item not in state["owned"]:
                        abort(403)
                    state[catalog[item][0]] = item
            elif op == "remove" and item in (SLOTS if modern else LEGACY_SLOTS):
                state[item] = ""
            elif op == "apply":
                selections = {}
                for slot in SLOTS:
                    # Old clients don't send the new fields. Leaving them out must never strip the outfit.
                    accepts = modern or slot in LEGACY_SLOTS
                    selected = data.get(slot, state[slot]) if accepts else state[slot]
                    if not isinstance(selected, str) or (selected and
                        (selected not in state["owned"] or catalog.get(selected, (None,))[0] != slot)):
                        abort(403)
                    selections[slot] = selected
                state.update(selections, skin=skin_png(data.get("skin")))
            elif op == "skin":
                state["skin"] = skin_png(data.get("skin"))
            elif op in ("save","load") and item in ("1","2"):
                if op == "save":
                    state["sets"][item] = {k:state[k] for k in (*SLOTS, "skin")}
                elif item in state["sets"]:
                    state.update(dict.fromkeys(SLOTS, ""))
                    state.update(state["sets"][item])
                else:
                    abort(400)
            elif op != "view":
                abort(400)
            if op != "view":
                db.execute("INSERT OR REPLACE INTO wardrobes VALUES(?,?)", (name,json.dumps(state)))
            if modern:
                purchased_pieces = BUNDLE_PIECES & set(state["owned"])
                visible.update({piece: catalog[piece] for piece in purchased_pieces})
                visible_prices.update({piece: None for piece in purchased_pieces})
            account = db.execute("SELECT id FROM password_users WHERE name=?", (name,)).fetchone()
            wallet = {}
            if account:
                wallet["balance"] = db.execute(
                    "SELECT COALESCE(SUM(amount),0) FROM coin_ledger WHERE account=?", account).fetchone()[0]
        if "hood" in visible and request.accept_languages.best_match(("ru", "en"), default="ru") == "en":
            visible = visible | {"hood": ("hat", "Blue-and-White Cap")}
        return jsonify(**{k:v for k,v in state.items() if k!="sets"}, sets=list(state["sets"]),
                       catalog=visible, prices=visible_prices, catalogVersion=2 if modern else 1,
                       rarities={key: rarities[key] for key in visible if key in rarities} if modern else {},
                       bundleOnly=sorted(BUNDLE_PIECES & set(visible)) if modern else [],
                       bundles={key: dict(bundle, owned=set(bundle["pieces"].values()).issubset(state["owned"]))
                                for key, bundle in BUNDLES.items()} if modern and bundle_sales else {}, **wallet)

