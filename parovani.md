# Párování dat – MHD Brno
Čas (UTC): 2026-12-16 05:01:28
Ukázka routes: [{'route_id': 'L104D99', 'agency_id': '99', 'route_short_name': '104', 'route_long_name': 'Brno - Pohořelice - Vlasatice - Hrušovany nad Jevišovkou - Hevlín - Laa an der Thaya', 'route_type': '3', 'route_color': '00E68C', 'route_text_color': ''}, {'route_id': 'L105D99', 'agency_id': '99', 'route_short_name': '105', 'route_long_name': 'Brno - Modřice - Pohořelice - Pasohlávky - Dolní Dunajovice - Mikulov', 'route_type': '3', 'route_color': '00E68C', 'route_text_color': ''}, {'route_id': 'L106D99', 'agency_id': '99', 'route_short_name': '106', 'route_long_name': 'Brno - Slavkov u Brna - Žarošice - Dražůvky - Kyjov', 'route_type': '3', 'route_color': '00E68C', 'route_text_color': ''}]
route_color hodnoty: [('7FFFAA', 192), ('2C82C8', 33), ('2C89C8', 29), ('800000', 28), ('008033', 14), ('000000', 12), ('00E68C', 6), ('C1193A', 3)]
Ukázka stops (5): [{'stop_id': 'U15775Z2', 'stop_name': 'Hevlín, škola', 'stop_lat': '48.751285', 'stop_lon': '16.380187', 'zone_id': '570', 'location_type': '0', 'parent_station': 'U15775N1', 'wheelchair_boarding': '2', 'platform_code': ''}, {'stop_id': 'U15773Z2', 'stop_name': 'Hevlín, cihelna', 'stop_lat': '48.761387', 'stop_lon': '16.38346', 'zone_id': '570', 'location_type': '0', 'parent_station': 'U15773N2', 'wheelchair_boarding': '2', 'platform_code': ''}, {'stop_id': 'U15627Z2', 'stop_name': 'Hrabětice', 'stop_lat': '48.796862', 'stop_lon': '16.395222', 'zone_id': '560', 'location_type': '0', 'parent_station': 'U15627N3', 'wheelchair_boarding': '2', 'platform_code': ''}, {'stop_id': 'U15640Z2', 'stop_name': 'Šanov, u mostu', 'stop_lat': '48.799235', 'stop_lon': '16.386832', 'zone_id': '560', 'location_type': '0', 'parent_station': 'U15640N4', 'wheelchair_boarding': '2', 'platform_code': ''}, {'stop_id': 'U15639Z2', 'stop_name': 'Šanov, požární zbrojnice', 'stop_lat': '48.802143', 'stop_lon': '16.373927', 'zone_id': '560', 'location_type': '0', 'parent_station': 'U15639N5', 'wheelchair_boarding': '2', 'platform_code': ''}]
location_type: Counter({'0': 7617, '1': 3255}), parent_station vyplněno: 7617
Uzlů U<číslo>: 3254; stop_id jiného tvaru: ['U15775N1', 'U15773N2', 'U15627N3', 'U15640N4', 'U15639N5', 'U15637N6', 'U15628N7', 'U15634N8', 'U15631N9', 'U15632N10']
Ukázka trips: [{'route_id': 'L104D99', 'service_id': '1', 'trip_id': '1', 'trip_headsign': 'ÚAN Zvonařka', 'wheelchair_accessible': '1', 'block_id': '', 'direction_id': '1', 'bikes_allowed': '0', 'exceptional': '0'}, {'route_id': 'L104D99', 'service_id': '1', 'trip_id': '2', 'trip_headsign': 'Laa an der Thaya, Therme', 'wheelchair_accessible': '1', 'block_id': '', 'direction_id': '0', 'bikes_allowed': '0', 'exceptional': '0'}, {'route_id': 'L104D99', 'service_id': '1', 'trip_id': '3', 'trip_headsign': 'Pohořelice, náměstí', 'wheelchair_accessible': '1', 'block_id': '', 'direction_id': '1', 'bikes_allowed': '0', 'exceptional': '0'}]
Ukázka api.txt: ['Linka/CVlaku = trip_id: 104/4 = 1', 'Linka/CVlaku = trip_id: 104/5 = 2', 'Linka/CVlaku = trip_id: 104/14 = 3', 'Linka/CVlaku = trip_id: 104/13 = 4']
Ukázka stop_times: [{'trip_id': '1', 'arrival_time': '4:32:00', 'departure_time': '4:32:00', 'stop_id': 'U15775Z2', 'stop_sequence': '1', 'pickup_type': '0', 'drop_off_type': '0', 'bikes_allowed': '2'}, {'trip_id': '1', 'arrival_time': '4:34:00', 'departure_time': '4:34:00', 'stop_id': 'U15773Z2', 'stop_sequence': '2', 'pickup_type': '3', 'drop_off_type': '3', 'bikes_allowed': '2'}, {'trip_id': '1', 'arrival_time': '4:39:00', 'departure_time': '4:39:00', 'stop_id': 'U15627Z2', 'stop_sequence': '3', 'pickup_type': '0', 'drop_off_type': '0', 'bikes_allowed': '2'}, {'trip_id': '1', 'arrival_time': '4:41:00', 'departure_time': '4:41:00', 'stop_id': 'U15640Z2', 'stop_sequence': '4', 'pickup_type': '0', 'drop_off_type': '0', 'bikes_allowed': '2'}, {'trip_id': '1', 'arrival_time': '4:43:00', 'departure_time': '4:43:00', 'stop_id': 'U15639Z2', 'stop_sequence': '5', 'pickup_type': '0', 'drop_off_type': '0', 'bikes_allowed': '2'}, {'trip_id': '1', 'arrival_time': '4:46:00', 'departure_time': '4:46:00', 'stop_id': 'U15637Z2', 'stop_sequence': '6', 'pickup_type': '0', 'drop_off_type': '0', 'bikes_allowed': '2'}]
GTFS-RT vozidel: 2341, různých label: 1171
WS zpráv za 90 s: 7824
Interval aktualizace polohy jednoho vozu: medián 10 s, 10% 10 s, 90% 10 s
Různých vozů: 991; IsInactive=true: 0
VType: Counter({4: 540, 2: 151, 0: 144, 5: 86, 1: 70}), LType: Counter({4: 529, 2: 153, 0: 144, 5: 86, 1: 79})
Delay: [(0.0, 640), (1.0, 168), (2.0, 93), (3.0, 40), (4.0, 16), (5.0, 13), (6.0, 5), (8.0, 4), (9.0, 4), (7.0, 2), (134.0, 1), (12.0, 1), (487.0, 1), (14.0, 1), (17.0, 1)]
TimeUpdated stáří (s) medián: 11
LastStopID → uzel U{číslo}: nenalezeno 17 z 991; vzdálenost vozu od té zastávky: medián 174 m, 90% 1531 m, max 28809 m
FinalStopID je konečnou nějakého spoje linky LineName: 978 z 991
LineName, které nejsou v GTFS: ['600', 'BL1', 'BL2', 'CTP']
WS vůz má GTFS-RT vůz do 150 m: 509; z toho číslo sedí (ID začíná label): 276; linka trip_id == LineName: 311
Ukázky (WS ID, LineName, Course, RT id, RT label, RT trip, linka tripu, m):
- (21557, 'x514', '52801', '216160', '21616', '1795', '154', 22)
- (1911, '5', '00504', '19340', '1934', '', None, 51)
- (31001, 'S2', '12008', '310010', '31001', '555', 'S2', 8)
- (21495, '108', '10808', '216050', '21605', '9144', '802', 37)
- (2028, '40', '04001', '26710', '2671', '45323', '44', 134)
- (21851, '509', '50902', '218510', '21851', '5562', '509', 77)
- (21482, '663', '10608', '219840', '21984', '6899', '913', 4)
- (21498, '804', '80303', '216450', '21645', '8897', '801', 84)
- (3624, '26', '02531', '19410', '1941', '40684', '5', 105)
- (2037, '52', '07721', '75460', '7546', '47606', '68', 38)
- (21475, '561', '56004', '218250', '21825', '6420', '566', 110)
- (22020, '505', '50502', '220200', '22020', '5529', '505', 0)
Label 21003: 210030→trip 7456 (640 Bučovice, aut. st.), 210031→trip 20847 (640 Bučovice, aut. st.), 210032→trip 27821 (640 Bučovice, aut. st.)
Label 21051: 210510→trip 48160 (x75 Obřanský most), 210511→trip 56819 (x75 Obřanský most), 210512→trip 64797 (x75 Obřanský most)
Label 21371: 213710→trip 8218 (702 Úzká), 213711→trip 21247 (702 Úzká), 213712→trip 37062 (702 Úzká), 213713→trip 37476 (702 Úzká)
block_id vyplněno u tripů: 10123 z 72146; ukázka: ['', '', '', '', '']
