"""Krok 1: ověření zdrojů dat MHD Brno / IDS JMK.

Stáhne jízdní řád GTFS, GTFS-Realtime a krátce poslouchá WebSocket stream poloh.
Výsledek zapíše do vystup/zprava.md (+ vzorky dat).
"""
import asyncio
import csv
import io
import json
import os
import sys
import time
import urllib.request
import zipfile
from collections import Counter

OUT = "vystup"
os.makedirs(OUT, exist_ok=True)
zprava = []


def p(s=""):
    print(s)
    zprava.append(s)


def stahni(url, timeout=120):
    req = urllib.request.Request(url, headers={"User-Agent": "mhd-brno-overeni/0.1 (osobni aplikace)"})
    t = time.time()
    with urllib.request.urlopen(req, timeout=timeout) as r:
        data = r.read()
        return data, r.status, dict(r.headers), time.time() - t


GTFS_URLS = [
    "https://kordis-jmk.cz/gtfs/gtfs.zip",
    "https://www.arcgis.com/sharing/rest/content/items/379d2e9a7907460c8ca7fda1f3e84328/data",
]
RT_URLS = [
    "https://kordis-jmk.cz/gtfs/gtfsReal.dat",
]
WS_URL = "wss://gis.brno.cz/geoevent/ws/services/Kordis_stream/StreamServer/subscribe"

p("# Ověření zdrojů dat – MHD Brno")
p(f"Čas běhu (UTC): {time.strftime('%Y-%m-%d %H:%M:%S', time.gmtime())}")
p()

# ---------- GTFS ----------
p("## 1. Jízdní řád GTFS")
gtfs = None
for url in GTFS_URLS:
    try:
        data, st, hdr, dt = stahni(url, 300)
        p(f"- `{url}` → HTTP {st}, {len(data)/1e6:.1f} MB za {dt:.1f} s, Last-Modified: {hdr.get('Last-Modified')}")
        if gtfs is None and data[:2] == b"PK":
            gtfs = data
    except Exception as e:
        p(f"- `{url}` → CHYBA: {e!r}")

trips_by_id = {}
if gtfs:
    z = zipfile.ZipFile(io.BytesIO(gtfs))
    p()
    p("| soubor | velikost (MB) | řádků |")
    p("|---|---|---|")
    tabulky = {}
    for n in z.namelist():
        raw = z.read(n)
        rows = raw.count(b"\n")
        p(f"| {n} | {len(raw)/1e6:.2f} | {rows} |")
    def tab(n):
        if n not in z.namelist():
            return []
        return list(csv.DictReader(io.TextIOWrapper(z.open(n), encoding="utf-8-sig")))
    agency = tab("agency.txt")
    p()
    p(f"Dopravci (agency): {', '.join(a.get('agency_name','') for a in agency)[:400]}")
    routes = tab("routes.txt")
    typy = Counter(r.get("route_type") for r in routes)
    p(f"Linek: {len(routes)}, podle route_type: {dict(typy)}")
    p("Ukázka linek: " + ", ".join(f"{r.get('route_short_name')} ({r.get('route_type')})" for r in routes[:40]))
    p(f"Sloupce routes.txt: {list(routes[0].keys()) if routes else '-'}")
    stops = tab("stops.txt")
    p(f"Zastávek (stops): {len(stops)}; sloupce: {list(stops[0].keys()) if stops else '-'}")
    p("Ukázka zastávek: " + "; ".join(f"{s.get('stop_id')}={s.get('stop_name')}" for s in stops[:10]))
    trips = tab("trips.txt")
    trips_by_id = {t["trip_id"]: t for t in trips}
    p(f"Spojů (trips): {len(trips)}; sloupce: {list(trips[0].keys()) if trips else '-'}")
    p(f"Ukázka trip_id: {[t['trip_id'] for t in trips[:5]]}")
    cal = tab("calendar.txt")
    if cal:
        p(f"calendar: {len(cal)} řádků, od {min(c['start_date'] for c in cal)} do {max(c['end_date'] for c in cal)}")
    p(f"shapes.txt (trasy pro mapu): {'ANO' if 'shapes.txt' in z.namelist() else 'NE'}")
    with open(f"{OUT}/vzorek_routes.json", "w") as f:
        json.dump(routes[:50], f, ensure_ascii=False, indent=1)
else:
    p("GTFS se nepodařilo stáhnout.")
p()

# ---------- GTFS-RT ----------
p("## 2. GTFS-Realtime (polohy a zpoždění)")
try:
    from google.transit import gtfs_realtime_pb2
except Exception as e:
    p(f"Chybí knihovna gtfs-realtime-bindings: {e!r}")
    gtfs_realtime_pb2 = None

for url in RT_URLS:
    for pokus in range(2):
        try:
            data, st, hdr, dt = stahni(url, 60)
            p(f"- `{url}` (pokus {pokus+1}) → HTTP {st}, {len(data)/1e3:.0f} kB za {dt:.1f} s, Content-Type: {hdr.get('Content-Type')}")
            if not gtfs_realtime_pb2:
                break
            fm = gtfs_realtime_pb2.FeedMessage()
            fm.ParseFromString(data)
            ts = fm.header.timestamp
            p(f"  - header.timestamp: {ts} ({time.strftime('%H:%M:%S', time.gmtime(ts))} UTC, stáří {time.time()-ts:.0f} s), verze {fm.header.gtfs_realtime_version}")
            ents = fm.entity
            nveh = sum(1 for e in ents if e.HasField("vehicle"))
            ntu = sum(1 for e in ents if e.HasField("trip_update"))
            nal = sum(1 for e in ents if e.HasField("alert"))
            p(f"  - entit: {len(ents)} (vehicle {nveh}, trip_update {ntu}, alert {nal})")
            delays = []
            shoda = 0
            zaporne = 0
            for e in ents:
                if e.HasField("trip_update"):
                    tu = e.trip_update
                    if tu.HasField("delay"):
                        delays.append(tu.delay)
                    for stu in tu.stop_time_update:
                        for ev in (stu.arrival, stu.departure):
                            if ev.HasField("delay"):
                                delays.append(ev.delay)
                tid = None
                if e.HasField("vehicle") and e.vehicle.trip.trip_id:
                    tid = e.vehicle.trip.trip_id
                elif e.HasField("trip_update"):
                    tid = e.trip_update.trip.trip_id
                if tid and tid in trips_by_id:
                    shoda += 1
            zaporne = sum(1 for d in delays if d < 0)
            if delays:
                p(f"  - hodnot zpoždění: {len(delays)}, min {min(delays)} s, max {max(delays)} s, záporných (jede dřív): {zaporne}")
            else:
                p("  - žádné hodnoty delay v trip_update")
            p(f"  - trip_id nalezeno v GTFS jízdním řádu: {shoda} z {len(ents)}")
            linky = Counter()
            for e in ents:
                if e.HasField("vehicle"):
                    linky[e.vehicle.trip.route_id] += 1
            p(f"  - vozů podle route_id (top 15): {linky.most_common(15)}")
            with open(f"{OUT}/vzorek_rt.txt", "w") as f:
                f.write(str(fm.header))
                for e in list(ents)[:8]:
                    f.write("\n----\n" + str(e))
            p("  - ukázka prvních entit: viz vzorek_rt.txt")
            break
        except Exception as e:
            p(f"- `{url}` (pokus {pokus+1}) → CHYBA: {e!r}")
            time.sleep(5)
p()

# ---------- WebSocket ----------
p("## 3. WebSocket stream poloh (gis.brno.cz)")


async def ws():
    import websockets
    zpravy = []
    try:
        async with websockets.connect(WS_URL, open_timeout=30, max_size=None) as w:
            konec = time.time() + 45
            while time.time() < konec and len(zpravy) < 3000:
                try:
                    m = await asyncio.wait_for(w.recv(), timeout=max(1, konec - time.time()))
                    zpravy.append(m)
                except asyncio.TimeoutError:
                    break
    except Exception as e:
        p(f"- CHYBA připojení: {e!r}")
    return zpravy


try:
    zpravy = asyncio.run(ws())
    p(f"- `{WS_URL}` → zpráv za 45 s: {len(zpravy)}")
    if zpravy:
        with open(f"{OUT}/vzorek_ws.json", "w") as f:
            f.write("[\n" + ",\n".join(str(m) for m in zpravy[:15]) + "\n]")
        try:
            prvni = json.loads(zpravy[0])
            attrs = prvni.get("attributes", prvni)
            p(f"- klíče první zprávy: {list(attrs.keys())}")
            p(f"- ukázka: `{json.dumps(attrs, ensure_ascii=False)[:600]}`")
            vozy = set()
            zpozd = []
            for m in zpravy:
                try:
                    a = json.loads(m)
                    a = a.get("attributes", a)
                    vozy.add(a.get("id") or a.get("vehicleid") or a.get("ID"))
                    d = a.get("delay")
                    if isinstance(d, (int, float)):
                        zpozd.append(d)
                except Exception:
                    pass
            p(f"- různých vozů: {len(vozy)}")
            if zpozd:
                p(f"- delay: min {min(zpozd)}, max {max(zpozd)}, záporných: {sum(1 for d in zpozd if d < 0)}")
        except Exception as e:
            p(f"- zprávy nejsou JSON ({e!r}); začátek: {str(zpravy[0])[:300]}")
except Exception as e:
    p(f"- CHYBA: {e!r}")

with open(f"{OUT}/zprava.md", "w") as f:
    f.write("\n".join(zprava) + "\n")
