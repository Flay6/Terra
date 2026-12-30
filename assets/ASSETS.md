# Assets

Alle Sprites liegen in `assets/sprites/` als PNG mit Transparenz. Fehlt eine Datei oder stimmt ihre
Gesamtgröße nicht, zeichnet das Spiel einen Platzhalter per Code. Eigene Bilder einfach unter dem
genannten Namen ablegen und neu starten.

| Datei | Gesamtgröße | Einzelbild | Aufbau | Stand |
|---|---|---|---|---|
| `sprites/grass.png` | 64x16 | 16x16 | 4 Varianten nebeneinander | Platzhalter |
| `sprites/path.png` | 64x16 | 16x16 | 4 Varianten nebeneinander | Platzhalter |
| `sprites/water.png` | 32x16 | 16x16 | 2 Animationsframes | Platzhalter |
| `sprites/rock.png` | 16x16 | 16x16 | 1 Bild | Platzhalter |
| `sprites/bush.png` | 16x16 | 16x16 | 1 Bild | Platzhalter |
| `sprites/tree.png` | 48x64 | 48x64 | 1 Bild, Stamm unten mittig | Platzhalter |
| `sprites/player1.png` bis `sprites/player4.png` | 64x96 | 16x24 | 4 Laufphasen (Spalten), Zeilen: unten, links, rechts, oben. Je Spielerplatz eine Datei: Rot, Blau, Gelb, Violett | Platzhalter |

Weitere Dateien:

| Datei | Inhalt |
|---|---|
| `i18n/texts.properties` | alle deutschen Texte (UTF-8) |

Die Schrift ist vorerst die in libGDX enthaltene Standardschrift.
