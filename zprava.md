# Ověření zdrojů dat – MHD Brno
Čas běhu (UTC): 2026-12-16 05:00:37

## 1. Jízdní řád GTFS
- `https://kordis-jmk.cz/gtfs/gtfs.zip` → HTTP 200, 10.5 MB za 3.2 s, Last-Modified: Fri, 11 Dec 2026 05:50:18 GMT
- `https://www.arcgis.com/sharing/rest/content/items/379d2e9a7907460c8ca7fda1f3e84328/data` → HTTP 200, 10.5 MB za 0.5 s, Last-Modified: None

| soubor | velikost (MB) | řádků |
|---|---|---|
| routes.txt | 0.03 | 338 |
| stop_times.txt | 50.22 | 1217393 |
| stops.txt | 0.81 | 10873 |
| transfers.txt | 10.74 | 274546 |
| trips.txt | 3.61 | 72147 |
| agency.txt | 0.00 | 2 |
| api.txt | 2.92 | 72146 |
| calendar.txt | 0.01 | 377 |
| calendar_dates.txt | 0.09 | 5930 |

Dopravci (agency): IDS JMK (Data from: KORDIS JMK, DPMB)
Linek: 337, podle route_type: {'3': 283, '0': 12, '2': 28, '800': 14}
Ukázka linek: 104 (3), 105 (3), 106 (3), 107 (3), 108 (3), 109 (3), 10 (0), S5 (2), S2 (2), S21 (2), S22 (2), R9 (2), R11 (2), R19 (2), S71 (2), S8 (2), 12 (0), S3 (2), S31 (2), S51 (2), S52 (2), R13 (2), R50 (2), S82 (2), S81 (2), S9 (2), S4 (2), S41 (2), S42 (2), R12 (2), R54 (2), S6 (2), R8 (2), S61 (2), S91 (2), 151 (3), 152 (3), 153 (3), 154 (3), 156 (3)
Sloupce routes.txt: ['route_id', 'agency_id', 'route_short_name', 'route_long_name', 'route_type', 'route_color', 'route_text_color']
Zastávek (stops): 10872; sloupce: ['stop_id', 'stop_name', 'stop_lat', 'stop_lon', 'zone_id', 'location_type', 'parent_station', 'wheelchair_boarding', 'platform_code']
Ukázka zastávek: U15775Z2=Hevlín, škola; U15773Z2=Hevlín, cihelna; U15627Z2=Hrabětice; U15640Z2=Šanov, u mostu; U15639Z2=Šanov, požární zbrojnice; U15637Z2=Hrušovany nad Jevišovkou, žel. st.; U15628Z2=Hrabětice, rozcestí; U15634Z2=Hrušovany nad Jevišovkou, statek; U15631Z2=Hrušovany nad Jevišovkou, lékárna; U15632Z1=Hrušovany nad Jevišovkou, Lidická, VÚPP
Spojů (trips): 72146; sloupce: ['route_id', 'service_id', 'trip_id', 'trip_headsign', 'wheelchair_accessible', 'block_id', 'direction_id', 'bikes_allowed', 'exceptional']
Ukázka trip_id: ['1', '2', '3', '4', '5']
calendar: 376 řádků, od 20261211 do 20270501
shapes.txt (trasy pro mapu): NE

## 2. GTFS-Realtime (polohy a zpoždění)
- `https://kordis-jmk.cz/gtfs/gtfsReal.dat` (pokus 1) → HTTP 200, 232 kB za 1.5 s, Content-Type: application/octet-stream
  - header.timestamp: 1797397220 (05:00:20 UTC, stáří 23 s), verze 2.0
  - entit: 2350 (vehicle 2329, trip_update 0, alert 21)
  - žádné hodnoty delay v trip_update
  - trip_id nalezeno v GTFS jízdním řádu: 2231 z 2350
  - vozů podle route_id (top 15): [('', 2329)]
  - ukázka prvních entit: viz vzorek_rt.txt

## 3. WebSocket stream poloh (gis.brno.cz)
- `wss://gis.brno.cz/geoevent/ws/services/Kordis_stream/StreamServer/subscribe` → zpráv za 45 s: 3000
- klíče první zprávy: ['ID', 'IDB', 'IDC', 'VType', 'LType', 'Lat', 'Lng', 'Bearing', 'LineID', 'LineName', 'RouteID', 'Course', 'LF', 'Delay', 'LastStopID', 'FinalStopID', 'IsInactive', 'TimeUpdated', 'globalid']
- ukázka: `{"ID": 21475, "IDB": 0, "IDC": 0, "VType": 4, "LType": 4, "Lat": 48.750153, "Lng": 16.891363, "Bearing": 135.0, "LineID": 561, "LineName": "561", "RouteID": 9, "Course": "56004", "LF": "true", "Delay": 0.0, "LastStopID": 15732, "FinalStopID": 15754, "IsInactive": "false", "TimeUpdated": 1797397246380, "globalid": "{DE603E7C-31F7-F243-9A13-9925C3434881}"}`
- různých vozů: 978
