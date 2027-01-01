# Terra – STATUS

Stand: 01.01.2027 · Arbeitstitel „Terra" · 2D-Pixel-Action-RPG, Singleplayer und Koop für 1–4 Spieler

## Meilensteine

| Nr. | Inhalt | Status |
|---|---|---|
| 0 | Planung: Architektur, Netzwerk, Ordnerstruktur | erledigt, OK von Basti am 30.12.2026 |
| 1 | Projektgerüst, Bewegung, Kamera, Kollision (lokaler Server) | erledigt, OK von Basti am 30.12.2026 |
| 2 | Netzwerk-Grundlage: hosten, per IP beitreten | fertig am 30.12.2026, wartet auf OK von Basti |
| 3 | Grafik-Demo Waldszene | fertig am 01.01.2027, wartet auf OK von Basti |
| 4 | Kampf mit 2 Gegnertypen | offen |
| 5 | Dungeon-Generator | offen |
| 6 | Unendliche Weltkarte | offen |
| 7 | Speichersystem und Heimatbasis | offen |
| 8 | Beute, Inventar, Level-Ups, Fähigkeitenbaum | offen |
| 9 | Bosse, weitere Gegner, Biome, Modifikatoren | offen |
| 10 | Dedizierter Server, Docker, Wiederverbinden | offen |
| 11 | Menüs, Sound, Balancing, Feinschliff | offen |

## Ablage des Codes

Quelle für den Code ist seit dem 30.12.2026 das Repository https://github.com/Flay6/Terra (öffentlich). ZIPs gibt es weiterhin zum Testen unter Windows. Build-Ausgaben gehören nicht ins Repository, `referenz.png` auch nicht, solange die Rechte am Bild ungeklärt sind.

## Stand des Codes (Meilenstein 3)

**Starten** (Windows, Java 21 oder neuer, im Projektordner; der erste Start lädt Gradle und Bibliotheken):

| Befehl | Wirkung |
|---|---|
| `.\gradlew.bat run` | Startmenü: Einzelspieler, Koop hosten, Beitreten |
| `.\gradlew.bat runCoop` | lokaler Server und 2 Clients in Fenstern nebeneinander (Port 47810, Ausgaben in `client/build/coop`) |
| `.\gradlew.bat runServer --args="--port=47800 --seed=42"` | nur der Server ohne Grafik, Ende mit `stop` oder Strg+C |
| `.\gradlew.bat build` | bauen und alle Tests ausführen |
| `.\gradlew.bat benchmark` | 8 Szenen abspielen, FPS messen, Bilder in `client/build/benchmark` speichern (rund 15 s) |
| `.\gradlew.bat generateArt` | alle PNGs in `assets/sprites` neu zeichnen, überschreibt eigene Bilder |

Optionen für `run --args="..."`: `--single`, `--host[=Port]`, `--join=IP[:Port]`, `--seed=Zahl`, `--name=Name`, `--window=640x360+20+60`, `--quality=low|medium|high`, `--benchmark=Ordner`. Ohne die ersten drei erscheint das Menü.

**Tasten:** WASD bewegen, F3 Infos (FPS, Sprites, Uhrzeit, Verbindung, Ping, Korrekturen), F4 schlechte Leitung simulieren (aus, 80 ms/1 %, 150 ms/2 %), F5 Grafikmenü (Stufe, Uhrzeit, Ort, jeder Effekt einzeln), F11 Vollbild, Esc zurück zum Menü.

**Was es gibt**
- `shared`: fester Zeitschritt, SplitMix64, Testkarte aus Seed mit Hainen, Lichtungen und Fackeln (`TestMapGenerator`), Kollision, `PlayerMovement`, Uhrzeit aus dem Server-Tick (`WorldConfig`, `data/world.json`), Nachrichten und Codec. Transport: `MemoryConnection` (Singleplayer), `NetworkClient`, `NetworkHost` und `NetworkConnection` (Netty), `SimulatedConnection` (Ping, Schwankung, Verlust).
- `server`: `GameServer` (Simulation, Anmeldung, Prüfung der Client-Daten, Unterschiede je Client), `LocalServer` (Thread mit 60 Ticks/s, wahlweise mit offenem Port), `ServerLauncher` (eigener Prozess).
- `client`: `GameClient`, `Prediction`, `Interpolation`, `SnapshotClock`, `GameSession`, Startmenü, Grafikmenü, `Benchmark` und die Grafik aus Meilenstein 3 (siehe „Rendering").
- `client/src/art`: zeichnet alle Sprites per Code. Gehört nicht zum ausgelieferten Spiel.

**Was bewusst noch fehlt**

| Punkt | Geplant für |
|---|---|
| Nahtloser Boden für sehr große Karten (bisher ein Bild je Karte) | Meilenstein 5, falls Dungeons größer werden als etwa 250x250 Tiles |
| Identität mit Schlüsselpaar | Meilenstein 7, zusammen mit den gespeicherten Charakteren |
| Lichtstimmung automatisch nach Ort | Meilenstein 5 und 9; die 6 Stimmungen gibt es schon, wählbar über F5 |
| Wiederverbinden, Passwort, Kicken, einstellbares Spielerlimit | Meilenstein 10 |
| Grafikeinstellungen speichern, LAN-Suche, gespeicherter Name, Lobby, Pause im Singleplayer | Meilenstein 11 |
| Nur Relevantes in der Nähe senden | Meilenstein 4, bei höchstens 4 Figuren bringt es nichts |

**Geprüft am 01.01.2027 unter Windows 11** (Java 26, GeForce RTX 4070): Build und alle Tests, Einzelspieler im Fenster mit 1280x720, Server mit 2 Clients über UDP, `runCoop`, Ersatzbilder bei fehlenden Dateien. Gemessen ohne Bildsynchronisation: Hoch rund 1300 bis 1400 FPS, Mittel 1670, Niedrig 2160; mit 2 Clients zugleich über 900 je Client. **Nicht getestet:** schwächere oder integrierte Grafikkarten, Tastendrücke im Grafikmenü am echten Fenster (nur per Test), Vollbild, zwei verschiedene PCs, echtes Internet.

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
| Strahlen | `compose`, `rays` | Welt mal Licht, dann Strahlen und Nebel |
| Partikel | SpriteBatch | Pollen, Blätter, Schmetterlinge, Glühwürmchen |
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

Zielbild. Umgesetzt sind bisher Schritt 1 (Protokollversion, Prüfsumme der Spieldaten, dazu der Name), das Spielerlimit und die Sitzungsnummer; Nonce, Signatur und Passwort fehlen noch.

1. Client sendet Protokollversion, Spielversion und Prüfsumme der Spieldaten. Bei Abweichung kommt eine verständliche Meldung.
2. Server sendet eine Zufallszahl (Nonce).
3. Client antwortet mit Spielerkennung, Namen und Signatur der Nonce; falls nötig dazu ein Passwortnachweis per HMAC.
4. Server prüft Passwort, Spielerlimit und Signatur und sendet Welt-Seed, Fortschritt und eine zufällige Sitzungsnummer.
5. Der Client meldet sich mit der Sitzungsnummer über UDP. Pakete ohne gültige Nummer werden verworfen.

**Identität:** zufällige Kennung plus Ed25519-Schlüsselpaar (in Java 21 enthalten). Der geheime Schlüssel verlässt den PC nie; der Server speichert nur den öffentlichen.

### Bewegung und Zustand

- **Eingaben:** 60 pro Sekunde, verpackt in 30 Pakete/s. Jedes Paket wiederholt alle noch unbestätigten Eingaben (höchstens 60), damit Verluste nicht auffallen. Der Server verrechnet sie gleichmäßig, eine pro Tick, und puffert dafür bei schwankendem Ping automatisch etwas.
- **Zustandsupdates:** 30 pro Sekunde (jeder 2. Tick), nur Änderungen gegenüber dem zuletzt bestätigten Stand des jeweiligen Clients und nur Relevantes in seiner Nähe.
- **Eigene Figur:** sofort vorhergesagt. Mit jedem Update setzt der Client auf den Serverstand und spielt unbestätigte Eingaben erneut ab; kleine Abweichungen werden weich ausgeglichen.
- **Andere Figuren und Gegner:** rund 100 ms verzögert interpoliert.
- **Eigene Angriffe:** Animation sofort, Schaden erst nach Bestätigung. Der Server prüft Treffer gegen die Gegnerpositionen, die der Spieler gesehen hat, höchstens 250 ms zurück.
- **Gegnerangriffe:** immer mit Ankündigung, damit Ausweichen auch bei 150 ms Ping klappt.
- **Dungeon und Karte:** Server sendet Seed und Prüfsumme. Stimmt die Prüfsumme nicht, sendet er das Layout vollständig.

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
├─ identity.json                Kennung und geheimer Schlüssel
├─ settings.json
└─ worlds/<welt-id>/
   ├─ world.json, world.json.bak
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
19. Auf der Weltkarte entspricht das Level der Entfernung von der Basis. Jeder Weg führt damit alle 10 Level über einen Boss.

## Offene Punkte

| Punkt | Bis | Empfehlung |
|---|---|---|
| Projektordner auf dem PC | – | Code liegt im Repository, zum Testen gibt es eine ZIP |
| Schrift: bisher die Standardschrift aus libGDX | Meilenstein 11 | eigene Pixelschrift |
| Trifft die Grafik-Demo den Stil von `referenz.png`? | OK zu Meilenstein 3 | Basti entscheidet. Das Bild liegt in den Projektdateien unter `terra/referenz.png`, nicht im Repository; nur als Stilvorlage, nicht als Asset verwenden |

## Bekannte Fehler

Keine bekannt. Mit Java 26 meldet LWJGL beim Start `Unsupported JNI version detected`; das Spiel lief trotzdem ohne Probleme.

## Nächster Schritt

Nach Bastis OK Meilenstein 4 in einem neuen Chat: Kampf mit 2 Gegnertypen.
