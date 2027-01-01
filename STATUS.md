# Terra – STATUS

Stand: 01.01.2027 · Arbeitstitel „Terra" · 2D-Pixel-Action-RPG, Singleplayer und Koop für 1–4 Spieler

## Meilensteine

| Nr. | Inhalt | Status |
|---|---|---|
| 0 | Planung: Architektur, Netzwerk, Ordnerstruktur | erledigt, OK von Basti am 30.12.2026 |
| 1 | Projektgerüst, Bewegung, Kamera, Kollision (lokaler Server) | erledigt, OK von Basti am 30.12.2026 |
| 2 | Netzwerk-Grundlage: hosten, per IP beitreten | erledigt am 30.12.2026, in `main` zusammengeführt |
| 3 | Grafik-Demo Waldszene | erledigt, OK von Basti am 01.01.2027 |
| 4 | Kampf mit 2 Gegnertypen | erledigt, OK von Basti am 01.01.2027 |
| 5 | Dungeon-Generator | erledigt, OK von Basti, gemergt am 01.01.2027 |
| 6 | Unendliche Weltkarte | erledigt, OK von Basti („Ja passt alles“), gemergt am 01.01.2027 |
| 7 | Speichersystem und Heimatbasis | fertig am 01.01.2027, wartet auf OK von Basti |
| 8 | Beute, Inventar, Level-Ups, Fähigkeitenbaum | offen |
| 9 | Bosse, weitere Gegner, Biome, Modifikatoren | offen |
| 10 | Dedizierter Server, Docker, Wiederverbinden | offen |
| 11 | Menüs, Sound, Balancing, Feinschliff | offen |

## Ablage des Codes

Quelle für den Code ist seit dem 30.12.2026 das Repository https://github.com/Flay6/Terra (öffentlich). ZIPs gibt es weiterhin zum Testen unter Windows. Build-Ausgaben gehören nicht ins Repository, `referenz.png` auch nicht, solange die Rechte am Bild ungeklärt sind.

## Stand des Codes (Meilenstein 7)

**Starten** (Windows, Java 21 oder neuer, im Projektordner; der erste Start lädt Gradle und Bibliotheken):

| Befehl | Wirkung |
|---|---|
| `.\gradlew.bat run` | Startmenü: Einzelspieler, Koop hosten (beide mit Weltauswahl), Beitreten |
| `.\gradlew.bat runCoop` | lokaler Server und 2 Clients in Fenstern nebeneinander (Port 47810, Ausgaben und eigene Spielstände in `client/build/coop`) |
| `.\gradlew.bat runServer --args="--port=47800 --world=meine-welt"` | nur der Server ohne Grafik, Ende mit `stop` oder Strg+C. Weitere Optionen: `--home=Ordner`, für neue Welten `--seed=Zahl` und `--level=Zahl` |
| `.\gradlew.bat build` | bauen und alle Tests ausführen |
| `.\gradlew.bat benchmark` | 28 Szenen abspielen, in 5 davon kämpft die Figur selbstständig, 7 zeigen die Weltkarte, 6 die Raumtypen im Dungeon, 2 das Ausbaufenster, FPS messen, Bilder in `client/build/benchmark` speichern (rund 2 Minuten) |
| `.\gradlew.bat generateArt` | alle PNGs in `assets/sprites` neu zeichnen, überschreibt eigene Bilder |

Optionen für `run --args="..."`: `--single`, `--host[=Port]`, `--join=IP[:Port]`, `--world=1` bis `5` (nur mit `--single` oder `--host`; ohne diese Option wird dort nicht gespeichert), `--home=Ordner` (statt `.terra` im Benutzerordner), `--seed=Zahl` und `--level=Zahl` (nur für neue Welten; auf der Weltkarte ist bis zu diesem Level alles offen), `--name=Name`, `--window=640x360+20+60`, `--quality=low|medium|high`, `--benchmark=Ordner`. Ohne die ersten drei erscheint das Menü.

**Tasten:** WASD bewegen, Maus zielen, Linksklick Angriff (gedrückt halten wiederholt), Rechtsklick Spezialangriff, Leertaste Ausweichrolle, E benutzen (Portal, Gebäude, Truhe, Rune) oder halten, um einem Mitspieler aufzuhelfen, B am Portal das Portal ausbauen, F Heiltrank trinken, M Weltkarte ansehen, R und N auf die Bereit-Abfrage antworten, Q Waffe wechseln, F1 Hilfe, F3 Infos (FPS, Sprites, Uhrzeit, Verbindung, Ping, Korrekturen), F4 schlechte Leitung simulieren (aus, 80 ms/1 %, 150 ms/2 %), F5 Grafikmenü (Stufe, Uhrzeit, Ort, jeder Effekt einzeln), F11 Vollbild, Esc zurück zum Menü.

**Gebäude:** E davor öffnet das Fenster. W/S, Pfeiltasten oder Maus wählen, E, Enter oder Klick führt aus, Esc schließt. In der Weltauswahl löscht Entf eine Welt nach Rückfrage.

**Weltkarte:** E am Portal öffnet sie zum Aufbrechen, M überall in der Basis zum Ansehen. Ziehen oder WASD verschiebt, Mausrad oder + und - zoomt, Klick oder Pfeiltasten wählen einen Knoten. Aufbrechen mit E, Enter, dem Knopf oder einem zweiten Klick auf den Knoten. Rechtsklick zeigt ihn der Gruppe, C springt zum nächsten offenen Ziel, Esc oder M schließt.

**Was es gibt**
- `shared`: fester Zeitschritt, SplitMix64, Karte der Basis aus Seed mit festen Bauplätzen, Hainen und Fackeln (`BaseMapGenerator`), Kollision, `PlayerMovement`, Uhrzeit aus dem Server-Tick (`WorldConfig`, `data/world.json`), Nachrichten und Codec. Transport: `MemoryConnection` (Singleplayer), `NetworkClient`, `NetworkHost` und `NetworkConnection` (Netty), `SimulatedConnection` (Ping, Schwankung, Verlust).
- Kampf in `shared`: Regeln der Figur mit Angriff, Rolle, Ausdauer und Mana (`PlayerMovement`), Formeln (`Balancing`), Trefferprüfung (`HitTest`), A*-Suche (`Pathfinder`), Winkel als Ganzzahl (`Angles`), Daten in `player.json`, `weapons.json`, `projectiles.json`, `enemies.json`, `balancing.json`.
- Kampf in `server`: `Battle` (Treffer, Schaden, Geschosse, Wiederbelebung, Niederlage), `Enemy` (Zustandsautomat), `Camp` (Gegnerlager), `Interest` (was ein Spieler sehen kann).
- Kampf in `client`: `Shots` (Geschosse), `BattleView` (Spielstand in Bilder übersetzen), `Hud`, `PlayerControls` und `ActionBuffer` (Eingabe), `DemoPlayer` (spielt selbst, für Messung und Tests).
- `server`: `GameServer` (Simulation, Anmeldung, Prüfung der Client-Daten, Unterschiede je Client), `LocalServer` (Thread mit 60 Ticks/s, wahlweise mit offenem Port), `ServerLauncher` (eigener Prozess).
- `client`: `GameClient`, `Prediction`, `Interpolation`, `SnapshotClock`, `GameSession`, Startmenü, Grafikmenü, `Benchmark` und die Grafik aus Meilenstein 3 (siehe „Rendering").
- Dungeons in `shared/dungeon`: `DungeonGenerator` und `DungeonLayout` (Räume und Gänge aus dem Seed), `DungeonCheck` (spielt jeden Dungeon probehalber durch), `RunePuzzle`, `TrapCycle`, `Usable`. Werte in `data/dungeons.json`.
- Dungeons in `server`: `Area` (ein Ort mit Karte, Kampf und Spielern), `DungeonRun` (Ablauf im Dungeon), `ReadyVote` (Bereit-Abfrage), `EnemyGroup` (Gegner eines Raums).
- Dungeons in `client`: `DungeonHud`, dazu Tore, Stacheln, Truhen, Runen und Portale in `Scenery` und `WorldRenderer`.
- Weltkarte in `shared/world`: `WorldMap` (Knoten und Wege aus dem Seed), `MapNode`, `NodeType`, `MapProgress` (was geschafft und offen ist). Werte in `data/worldmap.json`.
- Weltkarte in `client`: `WorldMapView` (Ausschnitt, Zoom, Auswahl, ohne Grafik testbar), `WorldMapScreen` (Zeichnen), `MapArt`, `MapInput` (Maus).
- Basis in `shared/base`: `Resources`, `BuildingType` (mit Bauplatz), `BaseState`, `BaseRules` (Kosten, Wirkungen, Handel, warum etwas nicht geht). Server und Anzeige benutzen dieselben Regeln. Werte in `data/base.json` und `data/loot.json`.
- Basis und Speichern in `server`: `HomeBase` (Ausbau, Handel, Tränke), `LootTable` (Gold und Rohstoffe), Paket `save` mit `Worlds`, `WorldFolder`, `SaveFiles`, `WorldSave`, `CharacterSave`, `UnsavedWorld` (Welt ohne Dateien, für Messung und Tests).
- Basis in `client`: `WorldMenu` (Weltauswahl), `BasePanel` und `BaseHud`, `Identity` und `IdentityFile` (Kennung und Schlüssel).
- `client/src/art`: zeichnet alle Sprites per Code. Gehört nicht zum ausgelieferten Spiel.

**Was bewusst noch fehlt**

| Punkt | Geplant für |
|---|---|
| Nahtloser Boden für sehr große Karten (bisher ein Bild je Karte) | nur nötig, falls Karten größer werden als etwa 250x250 Tiles. Dungeons sind höchstens 216x105 |
| Eigene Landschaft und Gegner je Biom (Dungeons haben bisher nur Licht und Namen ihres Bioms) | Meilenstein 9 |
| Wiederverbinden, Passwort, Kicken, einstellbares Spielerlimit | Meilenstein 10 |
| Grafikeinstellungen speichern, LAN-Suche, gespeicherter Name, Lobby, Pause im Singleplayer | Meilenstein 11 |
| Ausrüstung in der Schmiede herstellen und verbessern (bisher nur mehr Schaden), Ausrüstung beim Händler, Tauschen zwischen Spielern | Meilenstein 8 |
| Händler-Knoten mit Waren (bisher ein normaler Dungeon), Ausrüstung in Truhen (bisher Gold, Rohstoffe, volles Leben, Ausdauer und Mana) | Meilenstein 8 |
| Echte Bosse (bisher zähere Gegner auf jedem 10. Level, sie geben schon Bosskerne), neue Modifikatoren beim Wiederholen der Biome | Meilenstein 9 |
| Minimap | Meilenstein 11 |
| Fähigkeiten auf 1 bis 4, XP, Waffen als Gegenstände (bisher Wechsel mit Q) | Meilenstein 8 |
| Geräusche bei Treffern | Meilenstein 11 |

**Kampf im Überblick**

| Waffe | Angriff | Spezialangriff |
|---|---|---|
| Schwert | schneller Hieb mit Ausfallschritt, 120 Grad | Rundumschlag, bricht Angriffe ab, kostet Ausdauer |
| Bogen | weiter Pfeil, kurze Spannzeit | durchschlagender Pfeil, lange Spannzeit, kostet Ausdauer |
| Stab | schnelle Funken, mittlere Reichweite, kostet wenig Mana | Feuerball mit Explosion, kostet Mana |

| Gegner | Verhalten |
|---|---|
| Dornling | Nahkämpfer, läuft auf den Spieler zu. Ein roter Kreisausschnitt kündigt den Schlag 0,6 s vorher an |
| Sporling | Fernkämpfer, hält Abstand und weicht zurück. Eine gestrichelte Linie zeigt 0,7 s vorher die Schussrichtung |

- 12 Lager mit je 3 Gegnern (mehr im Koop) abseits des Startpunkts, 30 s nach dem Sieg kommen neue. Der Startpunkt ist sicher.
- Die Rolle schützt 14 von 18 Ticks. Spieler verletzen sich nicht gegenseitig.
- Bei 0 Leben kampfunfähig: Mitspieler können 30 s lang aufhelfen (2 s E halten). Liegt die ganze Gruppe, geht es nach 3 s am Startpunkt weiter.

**Dungeons im Überblick**

- Das Portal steht 4 Tiles über dem Startpunkt der Basis. Wer allein spielt, bricht sofort auf. Im Koop fragt das Spiel alle in der Basis, nach 30 s oder bei einem Nein verfällt die Abfrage.
- 7 Räume auf Level 1, alle 3 Level einer mehr, höchstens 18. Alle fünf Raumtypen kommen in jedem Dungeon vor.

| Raum | Aufgabe |
|---|---|
| Kampf | Alle Gegner besiegen, dann öffnen sich die Dornentore dahinter |
| Falle | Zwei Gruppen Stacheln stoßen abwechselnd zu, Warnung 0,7 s vorher |
| Rätsel | Alle Runen zum Leuchten bringen. Jede schaltet auch ihre Nachbarn um. Allein lösbar |
| Schatz | Jeder Spieler öffnet seine eigene Truhe |
| Ziel, alle 10 Level Boss | Zähere Gegner, danach öffnet sich das Portal nach Hause |

- Zurück geht es nur gemeinsam, auch beim Abbruch durch das Portal am Start. Ein geschaffter Dungeon schaltet seine Nachbarn auf der Weltkarte frei, für alle auf dem Server.
- Nach 30 s am Boden ist man im Dungeon ausgeschieden und schaut einem Mitspieler zu. Liegt die ganze Gruppe 3 s, endet der Dungeon als Niederlage.
- Wer während eines Dungeons beitritt, wartet in der Basis.

**Basis im Überblick**

Ausbau kostet Gold des Spielers, der baut, und Rohstoffe aus dem gemeinsamen Lager. Ab Stufe 6 kommen Bosskerne dazu. Jede Stufe kostet das 1,45-Fache der vorigen, höchste Stufe ist 10. Im Koop darf jeder ausbauen.

| Gebäude | Wirkung |
|---|---|
| Schmiede | +4 % Schaden je Stufe für alle (vorläufig, bis es Ausrüstung gibt) |
| Alchemist | verkauft Heiltränke. Höhere Stufen: mehr tragen, mehr Heilung |
| Lager | 120 Plätze je Rohstoff, jede Stufe das 1,5-Fache |
| Trainingsplatz | +5 % Leben und +2 Verteidigung je Stufe für alle |
| Händler | kauft und verkauft Rohstoffe, bessere Preise je Stufe. Der Erlös wird an alle verteilt |
| Portal | +4 % Rohstoffe aus Dungeons je Stufe über 1 |

- Gold und Rohstoffe gibt es nur in Dungeons: von Gegnern, aus Truhen und am Ziel. Das Biom bestimmt, was häufiger ist. Bosskerne gibt es am Ziel von Boss-Dungeons.
- Rohstoffe landen erst beim Verlassen des Dungeons im Lager. Bei einer Niederlage sind 50 % davon verloren, Gold bleibt. Was nicht ins Lager passt, verfällt, die Auswertung zeigt es an.
- Gold und Tränke gehören jedem Charakter einzeln, Rohstoffe und Gebäude der ganzen Gruppe.

**Speichern im Überblick**

- Fünf Plätze im Menü, der eigene Server benutzt Welten mit Namen. Gespeichert wird nur vom Server: in der Basis höchstens alle 5 s und nur bei Änderungen, nach jedem Dungeon, wenn ein Spieler geht und beim Beenden.
- Wer das Spiel mitten im Dungeon verlässt, verliert die dort gesammelten Rohstoffe.
- Jede Datei entsteht erst als temporäre Datei und ersetzt dann die alte, die als `.bak` bleibt. Ist eine Datei beschädigt, nimmt der Server das Backup.
- Eine Welt kann nur einmal gleichzeitig geöffnet sein. Welten aus neueren Versionen und beschädigte Welten öffnet das Spiel nicht und überschreibt sie auch nicht.
- Ein Charakter entsteht als Datei erst, wenn er etwas hat (Gold, Trank oder andere Waffe).

**Weltkarte im Überblick**

- Endloser Streifen von links nach rechts: Spalte = Level = Entfernung von der Basis, 3 bis 5 Knoten je Level, 2 Bosse auf jedem 10. Level. Praktische Grenze ist Level 1.000.000.
- Wege verbinden nur benachbarte Level und kreuzen sich nicht. Jeder Knoten ist von der Basis aus erreichbar, hat einen Weg weiter und lässt sich umgehen.
- Ein geschaffter Knoten öffnet alle direkt verbundenen, auch die zurück. Geschaffte Dungeons darf man wiederholen.
- Alle 20 Level wechselt das Biom: Wald, Höhle, Wüste, Eis, Vulkan, Schattenreich, dann von vorn.

| Knoten | Dungeon |
|---|---|
| Normal | wie bisher |
| Elite | ein Gegner mehr je Raum, alle mit 50 % mehr Leben |
| Schatz | eine Schatzkammer mehr |
| Händler | vorläufig wie normal |
| Boss | vorläufig zähere Gegner am Ausgang |

- Im Koop sehen alle dieselbe Karte. Rechtsklick markiert einen Knoten 8 s lang in der Farbe des Spielers. Aufbrechen darf jeder am Portal, danach kommt die Bereit-Abfrage, auch über der offenen Karte.
- Die Karte hält das Spiel nicht an. Sie schließt sich, wenn die Figur getroffen wird oder den Ort wechselt.

**Geprüft am 01.01.2027 unter Windows 11** (Java 26, GeForce RTX 4070): Build und alle 245 Tests. Neu geprüft sind Kosten und Wirkungen der Gebäude, Speichern und Laden, beschädigte und neuere Dateien, Anmeldung mit falschem Schlüssel, ungültige Ausbau- und Handelswünsche, und 4 Clients bei 150 ms Ping und 2 % Verlust, die gemeinsam ausbauen und nach einem Neustart alles wiederfinden. Im echten Fenster, per Skript mit Tasten und Mausklicks bedient: neue Welt anlegen, Schmiede und Alchemist bauen, Tränke kaufen, beenden, wieder laden, Welt löschen, Dungeon abbrechen; Hosten und Beitreten mit zwei Fenstern; `runCoop` mit Bereit-Abfrage, gemeinsamem Aufbruch und Speichern am Ende. Für das Bauen waren Gold und Rohstoffe in den Testdateien vorgegeben. Gemessen ohne Bildsynchronisation: Basis auf Hoch rund 1500 bis 1670 FPS, Dungeon rund 930 bis 1320, beim Betreten eines Dungeons weiter einmalig rund 0,2 s Pause. **Nicht getestet:** einen Dungeon von Hand gewinnen oder verlieren und die Beute im Fenster ablesen (das machen bisher nur die automatischen Tests), ob Preise und Beute Spaß machen, schwächere oder integrierte Grafikkarten, Vollbild, zwei verschiedene PCs, echtes Internet.

## Technik und Versionen

Geprüft am 30.12.2026 auf Maven Central und services.gradle.org.

| Baustein | Version | Zweck |
|---|---|---|
| Java | 21 | alle Module |
| Gradle Wrapper | 9.9.4 | Build |
| libGDX, LWJGL3-Backend | 1.14.2 | nur `client` |
| Netty | 4.2.22.Final | TCP und UDP in `shared`, später LAN-Suche |
| Gson | 2.15.0 | JSON für Spielinhalte und Spielstände |
| JUnit | 6.1.3 | Tests |

## Architektur

```
client (libGDX) ──► server (ohne Grafik) ──► shared (ohne Grafik)
      └────────────────────────────────────────►┘
```

- **shared**: Bewegung und Kollision, Seed-Generatoren, Formeln, Datenmodelle, Nachrichten und Codec. Keine libGDX-Abhängigkeit, damit Grafikklassen dort gar nicht verfügbar sind.
- **server**: maßgebliche Simulation, KI, Treffer, Beute, Speichern, Sitzungen. Läuft als eigenes JAR oder eingebettet im Client.
- **client**: Eingabe, Vorhersage, Interpolation, Rendering, UI, Sound. Hängt von `server` ab, weil Singleplayer und Hosten den Server im selben Prozess starten.

**Ein Ablauf für alle Modi**

| Modus | Server | Transport |
|---|---|---|
| Singleplayer | eigener Thread im Client | Warteschlangen im Speicher, kein offener Port, pausierbar |
| Koop hosten | eigener Thread im Client | Host im Speicher, Mitspieler über Netty |
| Dedizierter Server | eigener Prozess | Netty |

Auch der Speicher-Transport benutzt denselben Codec. Netzwerkfehler fallen so schon im Singleplayer auf.

**Zeitschritt und Threads**
- Der Server rechnet fest mit 60 Ticks/s. Der Spielzustand gehört allein dem Server-Thread; Netty-Threads legen geprüfte Nachrichten nur in eine Warteschlange.
- Der Client rechnet die Vorhersage mit 60 Ticks/s und rendert unabhängig davon mit Zwischenwerten.
- Dateien werden in einem eigenen Thread geschrieben, aus einer unveränderlichen Kopie des Zustands.

**Spielzustände des Servers:** Basis → Bereit-Abfrage → Dungeon → Auswertung → Basis. Die Weltkarte ist eine Ansicht in der Basis.

**Seeds**
- Eigener Zufallsgenerator (SplitMix64), nur Ganzzahlen in den Generatoren. Damit ist das Ergebnis auf jedem Betriebssystem gleich.
- Getrennte Zufallsströme je Zweck (Räume, Gegner, Dekoration). Beute würfelt der Server mit geheimem Zufall, nicht aus dem Welt-Seed.
- Die Welt speichert eine `generatorVersion`, damit spätere Änderungen am Generator alte Welten nicht verändern.

**Zahlen:** `double` für skalierte Werte. Gegnerleben = Basis · 1,08^Level bis Level 100, danach Wert bei 100 · (Level/100)^p, p in JSON (Startwert 3). Alle Formeln in `Balancing`.

**Rendering:** Framebuffer mit 640x360, danach ganzzahlig skaliert mit schwarzen Rändern bei nicht passender Auflösung. `WorldRenderer` führt die Durchgänge in dieser Reihenfolge aus:

| Durchgang | Shader | Inhalt |
|---|---|---|
| Welt | `ground`, `world` | fertig gerechneter Boden mit bewegtem Wasser, dann alle Sprites nach y sortiert. Die Deckung des Bildes speichert die Höhe über dem Boden, 1 = leuchtet selbst |
| Schatten | `shadow`, `blur` | Form jedes Sprites in Sonnenrichtung auf den Boden gelegt und weichgezeichnet |
| Lichtkarte | `light` | Umgebungslicht, Sonne, Wolken, Blätterschatten, breite Lichtbahnen, dazu Punktlichter |
| Ankündigungen | ShapeRenderer | Warnflächen der Gegner, über Gras und Schatten |
| Strahlen | `compose`, `rays` | Welt mal Licht, dann Strahlen und Nebel |
| Partikel | SpriteBatch | Pollen, Blätter, Schmetterlinge, Glühwürmchen, dann Geschosse, Hiebe und Funken |
| Bloom, Farbe | `bright`, `blur`, `grade` | Leuchten, Farbton, Sättigung, Kontrast, Vignette |

- `Terrain` macht aus den Tiles weiche Werte. Boden (`GroundBaker`) und Bewuchs (`Scenery`) benutzen dieselben Werte und passen so zusammen.
- Alle Sprites liegen auf einem Atlas (1024x1024), gepackt beim Laden. Rund 5500 Sprites brauchen 3 Zeichenaufrufe.
- Wind (`Wind`) und niedergetretenes Gras (`Trample`) verschieben nur die Oberkante der Sprites. Die Blätter bewegt der Shader in ganzen Pixeln.
- Lichtstimmungen stehen in `assets/light/moods.json`.

## Netzwerkkonzept

### Bibliothek: Netty 4.2

| Kandidat | Pflegestand | Bewertung |
|---|---|---|
| **Netty 4.2** | 4.2.22.Final vom 07.12.2026 | Gewählt. TCP, UDP und Broadcast, ohne Grafik nutzbar, Apache-2.0. Sitzungen und LAN-Suche schreiben wir selbst. |
| KryoNet (Original) | letzter Commit März 2020 | Passende Funktionen, aber nicht mehr gepflegt. |
| KryoNet-Fork crykn | letzter Commit November 2023 | TCP, UDP und LAN-Suche fertig, aber seit drei Jahren ohne Änderung. |
| jME3-Networking | 3.10.0 vom Dezember 2026 | Gepflegt, zieht aber `jme3-core`, also eine zweite Spiel-Engine, in den Server. |

### Kanäle

Standardport 47800 für TCP und UDP (gleiche Nummer), LAN-Suche auf UDP 47801. Beides einstellbar.

| Kanal | Inhalt |
|---|---|
| TCP, zuverlässig und geordnet | Anmeldung, Weltdaten, Gegner erscheint/stirbt, Schaden, Beute, Inventar, Chat, Bereit-Abfrage |
| UDP, unzuverlässig | Eingaben (Client → Server), Zustandsupdates (Server → Client), Zeitabgleich |

- Ein verlorenes TCP-Paket verzögert nur Ereignisse, nicht die Bewegung.
- UDP-Pakete höchstens 1189 Byte (1180 Byte Nachricht), um Fragmentierung zu vermeiden.
- Kommt UDP nicht durch (Firewall), laufen Eingaben und Updates über TCP weiter, mit Hinweis im Spiel. Der Client prüft UDP alle 250 ms und wechselt von selbst zurück.
- Der Server teilt beim Verbinden über TCP eine zufällige Sitzungsnummer mit. UDP-Pakete ohne sie oder von einer anderen IP werden verworfen.

### Anmeldung

Umgesetzt bis auf das Passwort (Meilenstein 10). Kennung, öffentlicher Schlüssel und Name stehen schon in der ersten Nachricht, Schritt 3 enthält nur noch die Signatur.

1. Client sendet Protokollversion, Spielversion und Prüfsumme der Spieldaten. Bei Abweichung kommt eine verständliche Meldung.
2. Server sendet eine Zufallszahl (Nonce).
3. Client antwortet mit Spielerkennung, Namen und Signatur der Nonce; falls nötig dazu ein Passwortnachweis per HMAC.
4. Server prüft Passwort, Spielerlimit und Signatur und sendet Welt-Seed, Fortschritt und eine zufällige Sitzungsnummer.
5. Der Client meldet sich mit der Sitzungsnummer über UDP. Pakete ohne gültige Nummer werden verworfen.

**Identität:** zufällige Kennung plus Ed25519-Schlüsselpaar (in Java 21 enthalten). Der geheime Schlüssel verlässt den PC nie; der Server speichert nur den öffentlichen. Ein zweites Fenster auf demselben PC bekommt eine eigene Identität (`identity-2.json`), denn jeder Charakter kann nur einmal im Spiel sein.

### Bewegung und Zustand

- **Eingaben:** 60 pro Sekunde, verpackt in 30 Pakete/s. Jedes Paket wiederholt alle noch unbestätigten Eingaben (höchstens 60), damit Verluste nicht auffallen. Der Server verrechnet sie gleichmäßig, eine pro Tick, und puffert dafür bei schwankendem Ping automatisch etwas.
- **Zustandsupdates:** 30 pro Sekunde (jeder 2. Tick), nur Änderungen gegenüber dem zuletzt bestätigten Stand des jeweiligen Clients und nur Relevantes in seiner Nähe.
- **Eigene Figur:** sofort vorhergesagt. Mit jedem Update setzt der Client auf den Serverstand und spielt unbestätigte Eingaben erneut ab; kleine Abweichungen werden weich ausgeglichen.
- **Andere Figuren und Gegner:** rund 100 ms verzögert interpoliert.
- **Eigene Angriffe:** Animation sofort, Schaden erst nach Bestätigung. Der Server prüft Treffer gegen die Gegnerpositionen, die der Spieler gesehen hat, höchstens 400 ms zurück. Bei 150 ms Ping sind es gemessen 20 bis 24 Ticks; mit der früher geplanten Grenze von 250 ms gingen dort rund die Hälfte der Treffer verloren.
- **Geschosse:** Der Server sendet nur Start, Richtung und Tick, den Flug rechnet jeder Client selbst. Eigene fliegen sofort los, fremde holen ihren Rückstand in 12 Ticks auf.
- **Gegnerangriffe:** immer mit Ankündigung, mindestens 0,5 s. Der Client zeigt sie in der Zeit, in der die eigene Eingabe beim Server wirkt, damit Ausweichen auch bei 150 ms Ping klappt.
- **Dungeon und Karte:** Server sendet Seed und Prüfsumme. Stimmt die Prüfsumme nicht, trennt der Client mit der Meldung, dass die Versionen nicht zusammenpassen. Änderungen wie offene Tore kommen einzeln als `TileChanged`.

### Schutz und Verbindungsabbruch

- Eigenes Binärformat, keine Java-Serialisierung. Jede Nachricht hat feste Größen- und Wertgrenzen.
- Höchstens 60 Eingaben/s werden verrechnet, Chat und Aktionen sind begrenzt. Wiederholte Verstöße trennen die Verbindung.
- Mehr als 120 Nachrichten/s auf Dauer oder 5 s ohne Anmeldung trennen die Verbindung.
- 10 s ohne Paket gilt als Abbruch. Der Platz bleibt 2 Minuten frei; Wiederverbinden läuft über dieselbe Identität.
- Beendet der Host, speichert der Server zuerst und trennt dann alle mit Meldung.
- Debug-Modus simuliert Ping, Schwankung und Paketverlust. TCP bekommt dabei nur Verzögerung.

### Bekannte Grenzen des Konzepts

- Beitritt über das Internet braucht beim Host eine Portfreigabe (TCP und UDP) oder ein VPN. Ein Vermittlungsserver ist nicht vorgesehen.
- Die LAN-Suche findet einen Docker-Server nur mit Host-Netzwerk. Beitritt per IP geht immer.
- Die Anmeldung schützt nicht vor jemandem, der den Datenverkehr unterwegs abfängt und weiterreicht.
- Der Datenverkehr ist nicht verschlüsselt. Geheime Schlüssel und Passwort werden aber nicht im Klartext übertragen.

## Ordnerstruktur

Zielbild. Pakete entstehen erst, wenn sie gebraucht werden, vorhanden ist bisher nur der oben beschriebene Teil.

```
terra/
├─ STATUS.md
├─ settings.gradle.kts, build.gradle.kts, gradlew, gradlew.bat
├─ gradle/                      Wrapper, libs.versions.toml
├─ shared/src/
│  ├─ main/java/terra/shared/
│  │  ├─ core/                  Zeitschritt, Zufall, Mathematik
│  │  ├─ world/                 Tiles, Kollision, Weltkarten-Generator
│  │  ├─ dungeon/               Dungeon-Generator, Pfadsuche
│  │  ├─ entity/                Bewegung, Zustände
│  │  ├─ combat/                Werte, Balancing
│  │  ├─ item/  base/           Items, Gebäude
│  │  ├─ net/                   Nachrichten, Codec, Transport
│  │  └─ data/                  JSON laden und prüfen
│  ├─ main/resources/data/      enemies, items, biomes, buildings, balancing (JSON)
│  └─ test/java/
├─ server/src/
│  ├─ main/java/terra/server/
│  │  ├─ core/                  Startpunkt, Tick-Schleife, Spielzustände
│  │  ├─ net/                   Sitzungen, Prüfung, LAN-Antwort
│  │  ├─ entity/  combat/       KI, Treffer, Schaden
│  │  ├─ dungeon/  item/  base/ Ablauf, Beute, Ausbau
│  │  └─ save/                  Speichern, Backup, Migration
│  └─ test/java/                dazu Test mit 4 simulierten Clients
├─ client/src/
│  ├─ main/java/terra/client/
│  │  ├─ core/                  Startpunkt, Bildschirme, Eingabe
│  │  ├─ net/                   Verbindung, Vorhersage, Interpolation
│  │  ├─ render/                Kamera, Licht, Schatten, Partikel, Shader
│  │  ├─ ui/                    Menüs, HUD, Inventar
│  │  └─ sound/
│  └─ test/java/
├─ assets/                      sprites, shaders, sounds, fonts, i18n, ASSETS.md
└─ docker/                      Dockerfile, docker-compose.yml (Meilenstein 10)
```

Spielstände liegen außerhalb des Projekts im Benutzerordner:

```
.terra/
├─ identity.json                Kennung und geheimer Schlüssel, identity-2.json für ein zweites Fenster
├─ settings.json                erst ab Meilenstein 11
└─ worlds/<welt-id>/            world-1 bis world-5 aus dem Menü
   ├─ world.json, world.json.bak   Seed, generatorVersion, geschaffte Knoten, Gebäude, Rohstoffe, Uhrzeit
   └─ characters/<spieler-id>.json, .bak
```

## Wichtige Entscheidungen

1. Netty 4.2 mit TCP für Ereignisse und UDP für Bewegung.
2. Singleplayer nutzt denselben Server und Codec wie Koop.
3. `shared` und `server` haben keine libGDX-Abhängigkeit.
4. Simulation 60 Ticks/s, Zustandsupdates 30/s.
5. Identität über Ed25519-Schlüsselpaar statt übertragenem Geheimnis.
6. Die Bewegungsregel gibt es nur einmal (`PlayerMovement`), Server und Vorhersage benutzen dieselbe Klasse.
7. Der Server verrechnet im Schnitt höchstens eine Eingabe pro Tick und holt höchstens 15 nach. Schnelleres Senden macht nicht schneller.
8. Positionen sind die Mitte der Füße in Pixeln, y wächst nach oben, Tile-Zeile 0 liegt unten.
9. Figur und Kamera runden dieselbe Position auf ganze Pixel, damit nichts gegeneinander zittert.
10. Ändert sich ein Generator oder das Nachrichtenformat, muss `MessageCodec.PROTOCOL_VERSION` steigen. Ein Test mit fester Prüfsumme erinnert daran.
11. Der Übertragungsweg (TCP oder UDP) hängt nur vom Nachrichtentyp ab (`MessageCodec.deliveryOf`).
12. Zustandsupdates enthalten nur Unterschiede zum letzten vom Client bestätigten Update.
13. Fremde Figuren werden 100 ms verzögert gezeigt (`SnapshotClock.DELAY_TICKS`).
14. Auch der Host spielt über `Connection` im Speicher, `GameServer` kennt keinen Unterschied zwischen Host und Gast.
15. Die Uhrzeit folgt aus dem Server-Tick und `world.json`, dafür gibt es keine eigene Nachricht. Uhrzeit und Ort im Grafikmenü ändern nur die eigene Ansicht.
16. Sprites haben nur ganz deckende oder ganz leere Pixel. Durchsichtig wird etwas über ein Punktmuster, zum Beispiel Kronen vor Figuren.
17. Die Sonne steht immer hinter der Szene, Schatten fallen nach unten. So verdeckt kein Ding seinen eigenen Schatten.
18. Protokollversion 3: neue Karte mit Fackeln und neue Datei `world.json`.
19. Protokollversion 4: Eingaben mit Zielrichtung, Waffe und gesehenem Tick, Updates mit Gegnern und Geschossen, Trefferereignis `Hit` über TCP.
20. Ein Client bekommt höchstens 24 Gegner und 16 Geschosse, die nächsten zuerst und nur aus dem Bild plus 64 Pixel Rand. So passt auch das vollste Update in ein UDP-Paket (per Test geprüft).
21. Treffer stoßen nur Gegner zurück, Spieler nicht. Ein Rückstoß vom Server käme bei hohem Ping als Ruck an.
22. Gegner zielen nach Entfernung, abzüglich des erhaltenen Schadens. Ab 460 Pixeln vom Lager kehren sie um und heilen.
23. Ein normaler Treffer bricht das Ausholen nicht ab, ein Spezialangriff schon.
24. Der Server rechnet Basis und Dungeon gleichzeitig als zwei `Area`. Jeder Ortswechsel bekommt eine Nummer (`visit`), die in Eingaben und Updates steht. So fallen verspätete UDP-Pakete vom alten Ort auf.
25. Der Takt der Stacheln folgt aus dem Server-Tick (`TrapCycle`) und wird nicht übertragen. Der Client zeigt ihn in der Zeit, in der die eigene Eingabe beim Server wirkt.
26. Dungeons sind ein Baum aus Räumen, Tore liegen nur vor den Räumen dahinter. Darum kann sich niemand einschließen.
27. Protokollversion 5: Ortswechsel, Bereit-Abfrage, Fortschritt, Tile-Änderungen, Auswertung und eine neue Karte mit Portal.
28. Ein Dungeon folgt aus Welt-Seed und Knoten-ID. Die ID ist Level mal 8 plus Spur, 0 ist die Basis. Die bis Meilenstein 5 benutzte ID (Level) gibt es nicht mehr.
29. Der Wunsch nach einem Dungeon gilt beim Server 0,5 s lang. Er kommt über TCP und überholt sonst die letzten Schritte zum Portal.
30. Auf der Weltkarte entspricht das Level der Entfernung von der Basis. Jeder Weg führt damit alle 10 Level über einen Boss.
31. Protokollversion 6: Knoten statt Level, geschaffte Knoten, Markierungen und Prüfsumme der Weltkarte in `Welcome`.
32. Der Client erzeugt die Weltkarte selbst aus dem Seed. Übertragen werden nur die IDs geschaffter Knoten, was offen ist, rechnet jeder aus. Ob ein Aufbruch erlaubt ist, entscheidet allein der Server.
33. Die Karte entsteht in Abschnitten von 10 Leveln, höchstens 12 bleiben im Speicher. Jeder Abschnitt lässt sich einzeln erzeugen.
34. Beim Zoomen ändern sich nur die Abstände, die Bilder bleiben 1:1 scharf. Klein herausgezoomt gibt es eigene kleine Zeichen.

35. Protokollversion 7: Anmeldung mit Signatur, Zustand der Basis, Gold, Tränke, Beute und Handel.
36. Das Gold für den Ausbau zahlt, wer baut, die Rohstoffe kommen aus dem gemeinsamen Lager. Bestätigen zwei Spieler denselben Ausbau gleichzeitig, gilt nur einer, der andere zahlt nichts.
37. Lässt sich die eigene `identity.json` nicht lesen, startet das Spiel keine neue Identität, sondern meldet es. Sonst wären alle Charaktere still verloren.
38. Ein fremder Schlüssel zu einer bekannten Kennung wird abgelehnt.

## Offene Punkte

| Punkt | Bis | Empfehlung |
|---|---|---|
| Projektordner auf dem PC | – | Code liegt im Repository, zum Testen gibt es eine ZIP |
| Schrift: bisher die Standardschrift aus libGDX | Meilenstein 11 | eigene Pixelschrift |
| Stimmen Schwierigkeit und Länge der Dungeons, Kosten der Gebäude und Menge der Beute? | laufend | Basti entscheidet beim Spielen. Alle Werte stehen in `shared/src/main/resources/data` |
| Stilvorlage `referenz.png` | – | Das Bild liegt in den Projektdateien unter `terra/referenz.png`, nicht im Repository; nur als Stilvorlage, nicht als Asset verwenden |

## Bekannte Fehler

Keine bekannt. Mit Java 26 meldet LWJGL beim Start `Unsupported JNI version detected`; das Spiel lief trotzdem ohne Probleme.

## Nächster Schritt

Nach Bastis OK Meilenstein 8 in einem neuen Chat: Beute, Inventar, Level-Ups und Fähigkeitenbaum. Dabei Schmiede und Händler um Ausrüstung erweitern und `CharacterSave` um die neuen Werte, mit höherer Versionsnummer und Übernahme alter Dateien.
