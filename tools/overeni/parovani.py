"""Krok 2a: ověření, jak spárovat živý stream (gis.brno.cz) s jízdním řádem GTFS a s GTFS-RT."""
import asyncio, csv, io, json, math, os, time, urllib.request, zipfile
from collections import Counter, defaultdict

OUT = "vystup"
os.makedirs(OUT, exist_ok=True)
Z = []
def p(s=""):
    print(s); Z.append(str(s))

def stahni(url, timeout=300):
    req = urllib.request.Request(url, headers={"User-Agent": "mhd-brno/0.1 (osobni aplikace)"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()

def vzd(a, b, c, d):
    r = 6371000; x = math.radians(d - b) * math.cos(math.radians((a + c) / 2)); y = math.radians(c - a)
    return r * math.hypot(x, y)

p("# Párování dat – MHD Brno")
p(f"Čas (UTC): {time.strftime('%Y-%m-%d %H:%M:%S', time.gmtime())}")
z = zipfile.ZipFile(io.BytesIO(stahni("https://kordis-jmk.cz/gtfs/gtfs.zip")))
def tab(n):
    return list(csv.DictReader(io.TextIOWrapper(z.open(n), encoding="utf-8-sig")))
routes = {r["route_id"]: r for r in tab("routes.txt")}
stops = {s["stop_id"]: s for s in tab("stops.txt")}
trips = {t["trip_id"]: t for t in tab("trips.txt")}
p(f"Ukázka routes: {list(routes.values())[:3]}")
p(f"route_color hodnoty: {Counter(r['route_color'] for r in routes.values()).most_common(8)}")
p(f"Ukázka stops (5): {list(stops.values())[:5]}")
p(f"location_type: {Counter(s['location_type'] for s in stops.values())}, parent_station vyplněno: {sum(1 for s in stops.values() if s['parent_station'])}")
uzly = defaultdict(list)
for sid, s in stops.items():
    if sid.startswith("U") and "Z" in sid:
        try: uzly[int(sid[1:sid.index("Z")])].append(s)
        except ValueError: pass
p(f"Uzlů U<číslo>: {len(uzly)}; stop_id jiného tvaru: {[k for k in stops if not (k.startswith('U') and 'Z' in k)][:10]}")
p(f"Ukázka trips: {list(trips.values())[:3]}")
p(f"Ukázka api.txt: {z.read('api.txt').decode('utf-8-sig').splitlines()[:4]}")
# poslední zastávka a pořadí spojů
posledni = {}; prvni_cas = {}; pocet = Counter()
st_sample = []
for i, r in enumerate(csv.DictReader(io.TextIOWrapper(z.open("stop_times.txt"), encoding="utf-8-sig"))):
    if i < 6: st_sample.append(r)
    t = r["trip_id"]; seq = int(r["stop_sequence"]); pocet[t] += 1
    if t not in posledni or seq > posledni[t][0]: posledni[t] = (seq, r["stop_id"])
p(f"Ukázka stop_times: {st_sample}")
konec_linky = defaultdict(set)  # (linka, uzel cile)
for t, (seq, sid) in posledni.items():
    try: konec_linky[routes[trips[t]["route_id"]]["route_short_name"]].add(int(sid[1:sid.index("Z")]))
    except Exception: pass

# GTFS-RT
from google.transit import gtfs_realtime_pb2
fm = gtfs_realtime_pb2.FeedMessage(); fm.ParseFromString(stahni("https://kordis-jmk.cz/gtfs/gtfsReal.dat", 60))
rt = []
for e in fm.entity:
    if e.HasField("vehicle"):
        v = e.vehicle
        rt.append(dict(id=v.vehicle.id, label=v.vehicle.label, trip=v.trip.trip_id, lat=v.position.latitude, lon=v.position.longitude, stop=v.stop_id, ts=v.timestamp))
p(f"GTFS-RT vozidel: {len(rt)}, různých label: {len(set(r['label'] for r in rt))}")

# WebSocket 90 s
async def ws():
    import websockets
    out = []
    async with websockets.connect("wss://gis.brno.cz/geoevent/ws/services/Kordis_stream/StreamServer/subscribe", open_timeout=30, max_size=None) as w:
        konec = time.time() + 90
        while time.time() < konec:
            try: m = await asyncio.wait_for(w.recv(), timeout=max(1, konec - time.time()))
            except asyncio.TimeoutError: break
            a = json.loads(m); a = a.get("attributes", a); a["_t"] = time.time(); out.append(a)
    return out
ws_z = asyncio.run(ws())
p(f"WS zpráv za 90 s: {len(ws_z)}")
poz = defaultdict(list)
for a in ws_z: poz[a["ID"]].append(a)
intervaly = []
for vid, l in poz.items():
    tt = sorted(set(a["TimeUpdated"] for a in l))
    intervaly += [(b - a) / 1000 for a, b in zip(tt, tt[1:])]
intervaly.sort()
if intervaly:
    p(f"Interval aktualizace polohy jednoho vozu: medián {intervaly[len(intervaly)//2]:.0f} s, 10% {intervaly[len(intervaly)//10]:.0f} s, 90% {intervaly[len(intervaly)*9//10]:.0f} s")
posl = {vid: l[-1] for vid, l in poz.items()}
p(f"Různých vozů: {len(posl)}; IsInactive=true: {sum(1 for a in posl.values() if a['IsInactive']=='true')}")
p(f"VType: {Counter(a['VType'] for a in posl.values())}, LType: {Counter(a['LType'] for a in posl.values())}")
p(f"Delay: {Counter(a['Delay'] for a in posl.values()).most_common(15)}")
p(f"TimeUpdated stáří (s) medián: {sorted(time.time()-a['TimeUpdated']/1000 for a in posl.values())[len(posl)//2]:.0f}")
# a) LastStopID → uzel GTFS
d_last = []; nenalez = 0
for a in posl.values():
    u = uzly.get(a["LastStopID"])
    if not u: nenalez += 1; continue
    d_last.append(min(vzd(a["Lat"], a["Lng"], float(s["stop_lat"]), float(s["stop_lon"])) for s in u))
d_last.sort()
p(f"LastStopID → uzel U{{číslo}}: nenalezeno {nenalez} z {len(posl)}; vzdálenost vozu od té zastávky: medián {d_last[len(d_last)//2]:.0f} m, 90% {d_last[len(d_last)*9//10]:.0f} m, max {d_last[-1]:.0f} m" if d_last else f"LastStopID nenalezeno: {nenalez}")
# b) FinalStopID = konečná nějakého spoje dané linky
ok = sum(1 for a in posl.values() if a["FinalStopID"] in konec_linky.get(a["LineName"], ()))
p(f"FinalStopID je konečnou nějakého spoje linky LineName: {ok} z {len(posl)}")
p(f"LineName, které nejsou v GTFS: {sorted(set(a['LineName'] for a in posl.values()) - set(r['route_short_name'] for r in routes.values()))[:30]}")
# c) WS ↔ GTFS-RT podle polohy a čísla vozu
shoda_id = 0; shoda_pol = 0; linka_ok = 0; ukazky = []
for a in posl.values():
    best = min(rt, key=lambda r: vzd(a["Lat"], a["Lng"], r["lat"], r["lon"]))
    d = vzd(a["Lat"], a["Lng"], best["lat"], best["lon"])
    if d < 150:
        shoda_pol += 1
        if len(ukazky) < 12: ukazky.append((a["ID"], a["LineName"], a["Course"], best["id"], best["label"], best["trip"], routes.get(trips.get(best["trip"], {}).get("route_id"), {}).get("route_short_name"), round(d)))
        if str(a["ID"]).startswith(best["label"]) or best["id"].startswith(str(a["ID"])): shoda_id += 1
        if routes.get(trips.get(best["trip"], {}).get("route_id"), {}).get("route_short_name") == a["LineName"]: linka_ok += 1
p(f"WS vůz má GTFS-RT vůz do 150 m: {shoda_pol}; z toho číslo sedí (ID začíná label): {shoda_id}; linka trip_id == LineName: {linka_ok}")
p("Ukázky (WS ID, LineName, Course, RT id, RT label, RT trip, linka tripu, m):")
for u in ukazky: p(f"- {u}")
# d) RT label → více tripů, který je aktuální?
podle_label = defaultdict(list)
for r in rt: podle_label[r["label"]].append(r)
uk = [l for l in podle_label.values() if len(l) > 2][:3]
for l in uk:
    p(f"Label {l[0]['label']}: " + ", ".join(f"{r['id']}→trip {r['trip']} ({routes.get(trips.get(r['trip'],{}).get('route_id'),{}).get('route_short_name')} {trips.get(r['trip'],{}).get('trip_headsign')})" for r in l))
p(f"block_id vyplněno u tripů: {sum(1 for t in trips.values() if t['block_id'])} z {len(trips)}; ukázka: {[t['block_id'] for t in list(trips.values())[:5]]}")
with open(f"{OUT}/parovani.md", "w") as f: f.write("\n".join(Z) + "\n")
with open(f"{OUT}/ws_vzorek90.json", "w") as f: json.dump(list(posl.values())[:60], f, ensure_ascii=False, indent=0)
