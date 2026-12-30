# Waypointer

Wegpunkt-Plugin für **Paper** mit nativen **Bedrock-Formularen** (Geyser + Floodgate) und Kisten-Menüs für Java-Spieler.
Funktional angelehnt an das Bedrock-Addon „Multiplayer Waypoint System“, aber eine eigenständige Neuentwicklung ohne Code oder Grafiken des Addons.

## Funktionen (Kurzfassung)

- Private und öffentliche Wegpunkte erstellen, umbenennen, Symbol wählen, Koordinaten aktualisieren, löschen
- Teleport mit Countdown (Stillstehen), Partikeln und Kamera-Effekt
- Wegpunkte aller Dimensionen sichtbar, Teleport z. B. direkt aus der Oberwelt in den Nether (umschaltbar)
- Öffentliche Wegpunkte für 1 Tag, 7 Tage oder unbegrenzt (nachträglich änderbar), unter „Teleport to waypoint“ mit Favoriten. Standard-Limits: 10 private und 5 öffentliche pro Spieler (im Control Panel änderbar)
- Temporärer **Todespunkt** an der Todesstelle (Dauer einstellbar, zählt nicht zum Limit)
- **Control Panel** für Admins: alle Einstellungen im Spiel, empfohlene Wegpunkte, Wegpunkte anderer Spieler
- Menü-Item (und Admin-Item) immer im Inventar: frei verschiebbar, aber nicht droppbar oder ablegbar, bleibt beim Tod erhalten; mit Verzauberungs-Glanz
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
| `data.yml` | Wegpunkte und Spielerdaten. Ältere Formate werden beim Start automatisch umgewandelt (`data-version`). Vorher wird `data.yml.backup-v<alte Version>` (z. B. `data.yml.backup-v1`) angelegt und nach erfolgreicher, geprüfter Umwandlung wieder gelöscht; bei Problemen bleibt es liegen und das Log nennt den Grund. Lässt sich kein Backup anlegen, wird `data.yml` nicht angefasst. Eine Datei aus einer neueren Plugin-Version (Downgrade) wird nur gelesen, nicht gespeichert. |

Außerdem räumt das Plugin Reste älterer Versionen auf: alte Jar-Dateien derselben oder einer älteren Version im `plugins/`-Ordner, die Jar des Vorgängers „MPWaypoints“ (dessen Ordner `plugins/MPWaypoints` wird übernommen) und eine vollständige `messages.yml` aus Version 1.0 (wird als `messages.yml.backup-<Datum>` gesichert und durch die neue, schlanke Datei ersetzt).

Auf einem neuen Server legt das Plugin beim ersten Start alle Dateien selbst an.

## Befehle

| Befehl | Beschreibung | Permission |
|---|---|---|
| `/waypoints` (`/wp`, `/waypoint`) | Wegpunkte-Menü öffnen | `waypointer.use` (Standard: alle) |
| `/waypoints reload` | Config und Texte neu laden | `waypointer.reload` (OP) |
| `/waypointmenu` | Menü-Item neu erhalten (auch `./waypoint-menu` im Chat) | `waypointer.use` |
| `/waypointsadmin [on\|off]` | Admin-Status ein-/ausschalten | `waypointer.admin.toggle` (OP) |

Weitere Permissions:

- `waypointer.admin`: dauerhaft Admin
- `waypointer.bypass.countdown`: kein Countdown
- `waypointer.bypass.cooldown`: kein Cooldown
- `waypointer.bypass.limit`: kein Limit für private und öffentliche Wegpunkte

## Bauen

```bash
./gradlew build          # Ergebnis: build/libs/Waypointer.jar
```

## Release veröffentlichen

GitHub Actions baut bei jedem Push und Pull Request und hängt die Jar als Artefakt an den Workflow-Lauf.
Maßgeblich ist allein die Version in `gradle.properties`; Git-Tags setzt man nicht selbst.
Ein Release entsteht automatisch beim Push auf `main`, wenn es zu dieser Version noch kein Release gibt:

1. `version=` in `gradle.properties` erhöhen, z. B. `version=1.3.0`
2. committen und auf `main` pushen

Der Workflow baut die Jar mit dieser Version und veröffentlicht das Release „Waypointer 1.3.0“ (`v1.3.0`) mit `Waypointer.jar`. Gibt es das Release schon, wird nichts veröffentlicht – ein Push ohne Versionsänderung erzeugt also kein neues Release.
Versionen mit Zusatz (z. B. `1.3.0-beta.1`) werden als Pre-Release veröffentlicht und nicht als „latest“ verwendet.

## Datenschutz

`plugins/Waypointer/data.yml` enthält Spielernamen, UUIDs, Favoritenlisten und die letzte Todesposition (solange der Todespunkt besteht). Das sind personenbezogene Daten der Spieler.
