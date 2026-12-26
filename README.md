# Waypointer

Wegpunkt-Plugin für **Paper** mit nativen **Bedrock-Formularen** (Geyser + Floodgate) und Kisten-Menüs für Java-Spieler.
Funktional angelehnt an das Bedrock-Addon „Multiplayer Waypoint System“, aber eine eigenständige Neuentwicklung ohne Code oder Grafiken des Addons.

## Funktionen (Kurzfassung)

- Wegpunkte erstellen, umbenennen, Symbol wählen, Koordinaten aktualisieren, löschen
- Teleport mit Countdown (Stillstehen), Partikeln und Kamera-Effekt
- Wegpunkte aller Dimensionen sichtbar, Teleport z. B. direkt aus der Oberwelt in den Nether (umschaltbar)
- Öffentliche Wegpunkte: veröffentlichen, erkunden, Favoriten, melden, Besucherliste, Blacklist
- Temporärer **Todespunkt** an der Todesstelle (Dauer einstellbar, zählt nicht zum Limit)
- **Control Panel** für Admins: alle Einstellungen im Spiel, Meldungen, empfohlene Wegpunkte, Wegpunkte anderer Spieler
- Menü-Item immer im Inventar: nicht droppbar, nicht ablegbar, bleibt beim Tod erhalten
- Deutsch und Englisch, weitere Sprachen über `messages.yml`

Details: [FUNKTIONSLISTE.md](FUNKTIONSLISTE.md)

## Voraussetzungen

| | |
|---|---|
| Server | Paper 1.21 oder neuer (nur stabile Paper-API, kein NMS) |
| Java | 21 |
| Bedrock (optional) | Geyser + Floodgate. Ohne Floodgate bekommen alle Spieler das Kisten-Menü. |

## Installation

`Waypointer.jar` aus dem [neuesten Release](../../releases/latest) in den Ordner `plugins/` legen und den Server starten.

Für automatische Deployments (z. B. Docker) gibt es eine feste Download-Adresse, die immer auf die neueste stabile Version zeigt:

```
https://github.com/<OWNER>/<REPO>/releases/latest/download/Waypointer.jar
```

## Updates

Einfach die Jar-Datei ersetzen und den Server neu starten. Von Hand muss nichts gelöscht oder angepasst werden, und es gibt keine versteckten Hilfsdateien.

| Datei | Verhalten bei einem Update |
|---|---|
| `config.yml` | Neue Einstellungen werden mit Kommentar ergänzt, eigene Werte nie überschrieben. Umbenannte oder entfernte Einstellungen und geänderte Standardwerte rechnet das Plugin über `config-version` um. |
| `messages.yml` | Enthält nur selbst geänderte Texte und eigene Sprachen. Alle anderen Texte kommen direkt aus dem Plugin und sind nach einem Update sofort aktuell. Unbekannte Schlüssel (Tippfehler, entfernte Texte) werden im Log gemeldet. |
| `messages-reference.yml` | Wird bei jedem Start neu geschrieben: alle eingebauten Texte zum Nachschlagen. Nicht bearbeiten. |
| `data.yml` | Wegpunkte und Spielerdaten, wird ohne Umwandlung weiterverwendet. |

Außerdem räumt das Plugin Reste älterer Versionen auf: alte Jar-Dateien derselben oder einer älteren Version im `plugins/`-Ordner, die Jar des Vorgängers „MPWaypoints“ (dessen Ordner `plugins/MPWaypoints` wird übernommen) und eine vollständige `messages.yml` aus Version 1.0 (wird als `messages.yml.backup-<Datum>` gesichert und durch die neue, schlanke Datei ersetzt).

Auf einem neuen Server legt das Plugin beim ersten Start alle Dateien selbst an.

## Befehle

| Befehl | Beschreibung | Permission |
|---|---|---|
| `/waypoints` (`/wp`) | Wegpunkte-Menü öffnen | `waypointer.use` (Standard: alle) |
| `/waypoints reload` | Config und Texte neu laden | `waypointer.reload` (OP) |
| `/waypointmenu` | Menü-Item neu erhalten (auch `./waypoint-menu` im Chat) | `waypointer.use` |
| `/waypointsadmin [on\|off]` | Admin-Status ein-/ausschalten | `waypointer.admin.toggle` (OP) |

Weitere Permissions:

- `waypointer.admin`: dauerhaft Admin
- `waypointer.bypass.countdown`: kein Countdown
- `waypointer.bypass.cooldown`: kein Cooldown
- `waypointer.bypass.limit`: kein Wegpunkt-Limit

## Bauen

```bash
./gradlew build          # Ergebnis: build/libs/Waypointer.jar
```

## Release veröffentlichen

GitHub Actions baut bei jedem Push und Pull Request und hängt die Jar als Artefakt an den Workflow-Lauf.
Ein Release entsteht durch ein Versions-Tag:

```bash
git tag v1.2.0
git push origin v1.2.0
```

Die Version im Tag wird in die `plugin.yml` übernommen. Tags mit Zusatz (z. B. `v1.3.0-beta.1`) werden als Pre-Release veröffentlicht und nicht als „latest“ verwendet.
Die Version in `gradle.properties` gilt nur für lokale Builds und Entwicklungs-Builds.

## Datenschutz

`plugins/Waypointer/data.yml` enthält Spielernamen, UUIDs, Besucherprotokolle öffentlicher Wegpunkte und die letzte Todesposition (solange der Todespunkt besteht). Das sind personenbezogene Daten der Spieler.
