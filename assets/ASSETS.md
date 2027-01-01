# Assets

Alle Sprites liegen in `assets/sprites/` als PNG mit Transparenz. Sie sind selbst erstellt: Der Code in
`client/src/art` zeichnet sie, es stecken keine fremden Grafiken darin.

**Eigene Bilder einsetzen:** Datei unter demselben Namen und mit derselben Gesamtgröße ablegen, neu starten.
Fehlt eine Datei oder stimmt ihre Größe nicht, zeichnet das Spiel einen Platzhalter und schreibt einen Hinweis
in die Konsole. Achtung: `gradlew generateArt` erzeugt alle Dateien neu und überschreibt eigene Bilder.

Dinge und Pflanzen stehen auf dem unteren Bildrand, Figuren 4 Pixel darüber. Pixel sind entweder ganz deckend
oder ganz durchsichtig. Schatten nicht mitzeichnen, die entstehen im Spiel.

| Datei | Gesamtgröße | Einzelbild | Aufbau |
|---|---|---|---|
| `tree_oak.png` | 288x128 | 96x128 | Eiche, 3 Varianten |
| `tree_linden.png` | 160x108 | 80x108 | Linde, 2 Varianten |
| `tree_birch.png` | 128x96 | 64x96 | Birke, 2 Varianten |
| `tree_pine.png` | 128x116 | 64x116 | Tanne, 2 Varianten |
| `bush.png` | 144x28 | 36x28 | 4 Varianten: schlicht, weiße Blüten, hell, rote Beeren |
| `rock.png` | 84x22 | 28x22 | 3 Varianten mit Moos |
| `stump.png` | 24x20 | 24x20 | 1 Bild |
| `torch.png` | 16x30 | 16x30 | Halterung ohne Flamme |
| `flame.png` | 48x16 | 12x16 | 4 Animationsframes, leuchtet von selbst |
| `grass_short.png` | 72x9 | 12x9 | 6 Varianten, die letzten 2 trocken |
| `grass_tall.png` | 90x20 | 18x20 | 5 Varianten |
| `grass_golden.png` | 90x24 | 18x24 | 5 Varianten |
| `fern.png` | 52x18 | 26x18 | 2 Varianten |
| `flowers_white.png` | 48x18 | 16x18 | 3 Varianten |
| `flowers_yellow.png` | 48x18 | 16x18 | 3 Varianten |
| `flowers_pink.png` | 32x18 | 16x18 | 2 Varianten |
| `flowers_violet.png` | 48x20 | 16x20 | 3 Varianten |
| `mushrooms.png` | 28x12 | 14x12 | 2 Varianten |
| `reeds.png` | 32x26 | 16x26 | 2 Varianten, Schilf am Ufer |
| `lily_pad.png` | 42x9 | 14x9 | 3 Varianten, die zweite blüht |
| `leaves_fallen.png` | 56x10 | 14x10 | 4 Varianten, flach am Boden |
| `player1.png` | 96x128 | 24x32 | Spieler 1 (Rot): 4 Laufphasen (Spalten), Zeilen: unten, links, rechts, oben |
| `player2.png` | 96x128 | 24x32 | Spieler 2 (Blau): 4 Laufphasen (Spalten), Zeilen: unten, links, rechts, oben |
| `player3.png` | 96x128 | 24x32 | Spieler 3 (Gelb): 4 Laufphasen (Spalten), Zeilen: unten, links, rechts, oben |
| `player4.png` | 96x128 | 24x32 | Spieler 4 (Violett): 4 Laufphasen (Spalten), Zeilen: unten, links, rechts, oben |
| `butterfly.png` | 27x24 | 9x8 | 3 Flügelphasen (Spalten), 3 Farben (Zeilen) |
| `leaf.png` | 24x12 | 6x6 | 4 Drehphasen (Spalten), 2 Farben (Zeilen) |
| `enemy_thornling.png` | 192x64 | 32x32 | Dornling: 4 Laufphasen, Ausholen, Zuschlagen (Spalten), Zeilen: links, rechts |
| `enemy_sporeling.png` | 192x64 | 32x32 | Sporling: 4 Laufphasen, Ausholen, Spucken (Spalten), Zeilen: links, rechts |
| `weapon_sword.png` | 22x9 | 22x9 | Schwert, zeigt nach rechts |
| `weapon_bow.png` | 14x24 | 14x24 | Bogen, zielt nach rechts |
| `weapon_staff.png` | 24x9 | 24x9 | Stab, zeigt nach rechts |
| `shot_arrow.png` | 16x5 | 16x5 | Pfeil, fliegt nach rechts |
| `shot_power_arrow.png` | 52x9 | 26x9 | durchschlagender Pfeil, 2 Animationsframes |
| `shot_spark.png` | 36x12 | 12x12 | Funke des Stabs, 3 Animationsframes |
| `shot_fireball.png` | 66x18 | 22x18 | Feuerball, 3 Animationsframes |
| `shot_spore.png` | 42x14 | 14x14 | Spore des Sporlings, 3 Animationsframes |
| `slash.png` | 320x80 | 80x80 | Hieb nach rechts um die Bildmitte, 4 Animationsframes |
| `spikes.png` | 64x16 | 16x16 | Stachelfalle von oben: eingefahren, Warnung, halb, ganz ausgefahren |
| `gate.png` | 60x28 | 20x28 | Dornentor, 3 Varianten |
| `chest.png` | 48x22 | 24x22 | Truhe: zu, offen |
| `rune.png` | 40x30 | 20x30 | Runenstein: dunkel, leuchtend |
| `rune_glow.png` | 30x14 | 10x14 | Zeichen des Runensteins, 3 Animationsframes, leuchtet von selbst |
| `portal.png` | 48x52 | 48x52 | Steinbogen ohne Leuchten |
| `portal_glow.png` | 112x36 | 28x36 | Wirbel im Portal, 4 Animationsframes, leuchtet von selbst |
| `building_forge.png` | 480x96 | 96x96 | Schmiede: Baustelle, dann Aussehen ab Stufe 1, 4, 7 und 10. Der Bauplatz ist 80x48 und liegt unten in der Mitte |
| `building_alchemist.png` | 480x96 | 96x96 | Alchemist: Baustelle, dann Aussehen ab Stufe 1, 4, 7 und 10. Der Bauplatz ist 80x48 und liegt unten in der Mitte |
| `building_storage.png` | 480x96 | 96x96 | Lager: Baustelle, dann Aussehen ab Stufe 1, 4, 7 und 10. Der Bauplatz ist 80x48 und liegt unten in der Mitte |
| `building_training.png` | 480x96 | 96x96 | Trainingsplatz: Baustelle, dann Aussehen ab Stufe 1, 4, 7 und 10. Der Bauplatz ist 80x48 und liegt unten in der Mitte |
| `building_trader.png` | 480x96 | 96x96 | Händler: Baustelle, dann Aussehen ab Stufe 1, 4, 7 und 10. Der Bauplatz ist 80x48 und liegt unten in der Mitte |
| `ground_grass.png` | 256x256 | 256x256 | nahtlose Fläche |
| `ground_meadow.png` | 256x256 | 256x256 | nahtlose Fläche, trockene Wiese |
| `ground_forest.png` | 256x256 | 256x256 | nahtlose Fläche, Waldboden |
| `ground_earth.png` | 256x256 | 256x256 | nahtlose Fläche, Weg |
| `ground_shore.png` | 256x256 | 256x256 | nahtlose Fläche, Ufer |
| `ground_water.png` | 256x256 | 256x256 | nahtlose Fläche, Grund des Wassers |
| `map_terrain.png` | 768x128 | 128x128 | Weltkarte, nahtlose Landschaft je Biom (Spalten): Wald, Höhle, Wüste, Eis, Vulkan, Schattenreich |
| `map_edge.png` | 192x128 | 32x128 | Weltkarte, ausgefranster linker Rand je Biom (Spalten), senkrecht nahtlos |
| `map_decor.png` | 96x144 | 24x24 | Weltkarte, 4 Dinge (Spalten) je Biom (Zeilen) |
| `map_node.png` | 110x66 | 22x22 | Knoten: normal, Elite, Schatz, Händler, Boss (Spalten), Zeilen: offen, geschafft, gesperrt |
| `map_node_small.png` | 50x30 | 10x10 | dieselben Knoten für kleine Maßstäbe |
| `map_base.png` | 32x30 | 32x30 | Heimatbasis auf der Weltkarte |
| `map_selection.png` | 30x30 | 30x30 | Rahmen um den gewählten Knoten |
| `map_ping.png` | 13x18 | 13x18 | Zeiger eines Spielers, hell, wird im Spiel eingefärbt |
| `map_flag.png` | 13x18 | 13x18 | Fahne über dem Knoten, in dem die Gruppe ist |
| `icons.png` | 78x13 | 13x13 | Symbole der Anzeigen: Holz, Stein, Erz, Bosskern, Gold, Trank |

Weitere Dateien:

| Datei | Inhalt |
|---|---|
| `shaders/*.vert`, `shaders/*.frag` | GLSL-Shader der einzelnen Durchgänge |
| `light/moods.json` | Lichtstimmungen: Tagesverlauf und 6 Orte (Farben, Strahlen, Nebel, Kontrast) |
| `i18n/texts.properties` | alle deutschen Texte (UTF-8) |

Die Schrift ist vorerst die in libGDX enthaltene Standardschrift.
