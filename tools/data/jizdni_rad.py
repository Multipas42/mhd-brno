"""Zmenší jízdní řád IDS JMK (GTFS, ~60 MB rozbalený) na malý soubor pro telefon.

Použití: python tools/data/jizdni_rad.py [cesta_nebo_url_gtfs.zip] [výstupní_adresář]
Výstup: jr.json.gz (+ jr-info.txt se statistikou).

Struktura jr.json (pole místo objektů kvůli velikosti):
  linky   [[název, typ (GTFS route_type), barva], ...]
  uzly    [[číslo uzlu U<n>, název, lat, lon], ...]           – zastávka jako celek
  zast    [[index uzlu, lat, lon, označení stanoviště], ...]  – jednotlivá nástupiště (U<n>Z<k>)
  trasy   [[index linky, cíl (headsign), [indexy zast...]], ...]
  profily [[index trasy, [minuty od začátku spoje pro každou zastávku]], ...]
  spoje   [[index profilu, index služby, odjezd z první zastávky v minutách od půlnoci], ...]
  sluzby  [[dny "1111100" (po–ne), od yyyymmdd, do yyyymmdd, [navíc dny], [vyjma dny]], ...]
"""
import csv, gzip, io, json, os, sys, time, urllib.request, zipfile
from collections import defaultdict

src = sys.argv[1] if len(sys.argv) > 1 else "https://kordis-jmk.cz/gtfs/gtfs.zip"
out = sys.argv[2] if len(sys.argv) > 2 else "jr-vystup"
os.makedirs(out, exist_ok=True)

if src.startswith("http"):
    req = urllib.request.Request(src, headers={"User-Agent": "mhd-brno/0.1 (osobni aplikace)"})
    with urllib.request.urlopen(req, timeout=300) as r:
        raw = r.read()
        zdroj_datum = r.headers.get("Last-Modified", "")
else:
    raw = open(src, "rb").read()
    zdroj_datum = ""
z = zipfile.ZipFile(io.BytesIO(raw))


def tab(n):
    if n not in z.namelist():
        return []
    return csv.DictReader(io.TextIOWrapper(z.open(n), encoding="utf-8-sig"))


def minuty(t):
    h, m, s = (int(x) for x in t.split(":"))
    return h * 60 + m + (1 if s >= 30 else 0)


def uzel_cislo(stop_id):
    # U1286Z1 → 1286
    return int(stop_id[1:stop_id.index("Z")])


# linky
linky, linka_idx = [], {}
for r in tab("routes.txt"):
    linka_idx[r["route_id"]] = len(linky)
    linky.append([r["route_short_name"], int(r["route_type"] or 3), r.get("route_color") or ""])

# zastávky
uzly, uzel_idx, zast, zast_idx = [], {}, [], {}
sum_pol = defaultdict(lambda: [0.0, 0.0, 0])
stops = [s for s in tab("stops.txt") if s.get("location_type", "0") in ("", "0")]
for s in stops:
    n = uzel_cislo(s["stop_id"])
    a = sum_pol[n]
    a[0] += float(s["stop_lat"]); a[1] += float(s["stop_lon"]); a[2] += 1
    if n not in uzel_idx:
        uzel_idx[n] = len(uzly)
        uzly.append([n, s["stop_name"], 0, 0])
for n, i in uzel_idx.items():
    a = sum_pol[n]
    uzly[i][2] = round(a[0] / a[2], 5)
    uzly[i][3] = round(a[1] / a[2], 5)
for s in stops:
    zast_idx[s["stop_id"]] = len(zast)
    sid = s["stop_id"]
    zast.append([uzel_idx[uzel_cislo(sid)], round(float(s["stop_lat"]), 5), round(float(s["stop_lon"]), 5),
                 s.get("platform_code") or sid[sid.index("Z"):]])

# služby (kalendář)
sluzby, sluzba_idx = [], {}
def sluzba(sid):
    if sid not in sluzba_idx:
        sluzba_idx[sid] = len(sluzby)
        sluzby.append(["0000000", 0, 0, [], []])
    return sluzby[sluzba_idx[sid]]
for c in tab("calendar.txt"):
    s = sluzba(c["service_id"])
    s[0] = "".join(c[d] for d in ("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"))
    s[1] = int(c["start_date"]); s[2] = int(c["end_date"])
for c in tab("calendar_dates.txt"):
    s = sluzba(c["service_id"])
    (s[3] if c["exception_type"] == "1" else s[4]).append(int(c["date"]))

# spoje
trips = {t["trip_id"]: t for t in tab("trips.txt")}
zastavky_spoje = defaultdict(list)
for r in tab("stop_times.txt"):
    zastavky_spoje[r["trip_id"]].append((int(r["stop_sequence"]), r["stop_id"], minuty(r["arrival_time"] or r["departure_time"])))

trasy, trasa_idx, profily, profil_idx, spoje = [], {}, [], {}, []
for tid, st in zastavky_spoje.items():
    t = trips.get(tid)
    if not t or t["route_id"] not in linka_idx:
        continue
    st.sort()
    zs = tuple(zast_idx[s[1]] for s in st)
    start = st[0][2]
    klic_t = (linka_idx[t["route_id"]], t.get("trip_headsign", ""), zs)
    if klic_t not in trasa_idx:
        trasa_idx[klic_t] = len(trasy)
        trasy.append([klic_t[0], klic_t[1], list(zs)])
    ti = trasa_idx[klic_t]
    off = tuple(s[2] - start for s in st)
    klic_p = (ti, off)
    if klic_p not in profil_idx:
        profil_idx[klic_p] = len(profily)
        profily.append([ti, list(off)])
    sluzba(t["service_id"])
    spoje.append([profil_idx[klic_p], sluzba_idx[t["service_id"]], start])
spoje.sort()

data = {
    "verze": 1,
    "vytvoreno": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
    "zdroj": zdroj_datum,
    "linky": linky, "uzly": uzly, "zast": zast, "trasy": trasy,
    "profily": profily, "spoje": spoje, "sluzby": sluzby,
}
js = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode()
with gzip.open(f"{out}/jr.json.gz", "wb", compresslevel=9) as f:
    f.write(js)
info = (f"vytvořeno {data['vytvoreno']}, zdroj {zdroj_datum}\n"
        f"linek {len(linky)}, uzlů {len(uzly)}, nástupišť {len(zast)}, tras {len(trasy)}, profilů {len(profily)}, "
        f"spojů {len(spoje)}, služeb {len(sluzby)}\n"
        f"JSON {len(js)/1e6:.2f} MB, gzip {os.path.getsize(out + '/jr.json.gz')/1e6:.2f} MB\n")
open(f"{out}/jr-info.txt", "w").write(info)
print(info)
