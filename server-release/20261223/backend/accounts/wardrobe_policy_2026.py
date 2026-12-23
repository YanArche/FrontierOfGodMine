"""Versioned shop and event policy; no balance migration."""
from datetime import datetime, timezone
import os

# The launcher/game deployment must explicitly set the actual activation second.
WINTER_EARLIEST_UTC=datetime(2026,12,22,23,tzinfo=timezone.utc).timestamp()
WINTER_START_UTC=int(os.environ.get("WW_WINTER_RELEASE_EPOCH","0"))
if WINTER_START_UTC and not WINTER_EARLIEST_UTC<=WINTER_START_UTC<datetime(2027,1,1,23,tzinfo=timezone.utc).timestamp():
    raise RuntimeError("invalid winter activation epoch")
WINTER_END_UTC=datetime(2027,1,1,23,tzinfo=timezone.utc).timestamp()
RANGES={"common":(25,50),"uncommon":(75,150),"rare":(175,250),"epic":(300,500),
        "legendary":(550,1500),"mythic":(1750,None)}
# Percentage along a tier. Clothing stays near the lower part; animated
# backs and auras are the high shelf. Capes without wings sit between.
WEIGHTS={"hat":44,"face":38,"torso":22,"legs":16,"feet":12,"hands":20,"title":28,
         "accessory":35,"cape":60,"aura":96,"wings":92}
ITEM_OVERRIDES={"scrap_wings":96,"moth_wings":92,"rift_arch":88,"greenhouse_pack":65,
                "scavenger_pack":50,"frost_goggles":48}
TRAVELER_PARTS={"face":(450,"epic"),"torso":(500,"epic"),"legs":(400,"epic"),"feet":(317,"epic")}
BUNDLE_DISCOUNT=10

def winter_active(epoch):
    return bool(WINTER_START_UTC) and WINTER_START_UTC<=epoch<WINTER_END_UTC

def activity_multiplier(epoch):
    return 2 if winter_active(epoch) else 1

def individual_price(sku,slot,rarity):
    if rarity=="free":
        return 0
    lo,hi=RANGES[rarity]
    weight=ITEM_OVERRIDES.get(sku, 96 if "aura" in sku else 92 if "wings" in sku or sku.endswith("_fins") else WEIGHTS.get(slot,42))
    # No upper limit was set for Mythic; +500 is an initial design range, not a cap.
    top=hi if hi is not None else lo+500
    value=5*((lo*100+(top-lo)*weight+250)//500)
    return max(lo,min(top,value))

def valid_band(price,rarity):
    if rarity=="free":return price==0
    lo,hi=RANGES[rarity]
    return lo<=price and (hi is None or price<=hi)

def bundle_total(prices):
    subtotal=sum(prices)
    # Whole game coins: round the discounted payment down, never up.
    return subtotal,subtotal*(100-BUNDLE_DISCOUNT)//100
