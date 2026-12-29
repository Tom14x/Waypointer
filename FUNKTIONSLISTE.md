# Funktions- und Menüliste – Waypointer 1.2

Paper-Plugin, funktional angelehnt an das Bedrock-Addon „Multiplayer Waypoint System“ (eigenständige Neuentwicklung ohne Code oder Grafiken des Addons). Alle Menüs gibt es für Bedrock als native Formulare (Geyser + Floodgate) und für Java als Kisten-Menüs, mit denselben Optionen. Das Plugin hieß zuerst „MPWaypoints“; beim ersten Start übernimmt es den alten Ordner `plugins/MPWaypoints` und ersetzt alte Menü-Items automatisch.

Markierung: **(eigen)** = gibt es im Original nicht oder anders.

---

## 1. Grundprinzip
- Zwei Arten von Wegpunkten **(eigen)**:
  - **Privat**: nur für den Besitzer, erscheinen in „Teleport to waypoint“.
  - **Öffentlich**: für alle Spieler, erscheinen in „Explore public waypoints“. Laufzeit 1 Tag, 7 Tage oder unbegrenzt; danach werden sie automatisch gelöscht.
- **Featured-Wegpunkte**: von Admins angelegt, ohne Besitzer, laufen nie ab, stehen in „Explore“ ganz oben.
- Limits pro Spieler, Standard **10 private** und **5 öffentliche**. Beide im Control Panel änderbar, auch je Dimension.
- `dimension-mode` **(eigen)**: `ALL` (Standard) zeigt die Wegpunkte aller Dimensionen und erlaubt Teleports zwischen Dimensionen; `WORLD` zeigt wie im Original nur die der aktuellen Dimension. Die Limits zählen bei `ALL` alle Dimensionen zusammen; maßgeblich ist der Wert der Dimension, in der man steht.
- Alle Werte, die pro Dimension gelten, lassen sich für „Alle Dimensionen (Standard)“ oder einzeln für Overworld/Nether/End einstellen. Gespeichert werden nur Abweichungen vom Standard.

## 2. Items
| Item | Verhalten |
|---|---|
| **Waypoints Menu** | Neue Spieler bekommen es beim ersten Join (abschaltbar). Benutzen öffnet das Menü. Fehlt es, kommt es automatisch zurück (abschaltbar), außerdem über `./waypoint-menu` im Chat oder `/waypointmenu`. |
| **Waypoints Control Panel** | Nur für Admins. Verschwindet, sobald die Berechtigung fehlt (z. B. nach `deop`). |
| Schutz (beide) | Frei in Hotbar und Inventar verschiebbar, aber nicht droppbar, nicht in Container, Bundles, Item-Rahmen, Rüstungsständer, Zweithand oder Rüstungsslots, nicht zum Craften. Beim Tod bleiben sie erhalten und kommen an ihren letzten Platz zurück. Keine Einstellung dafür **(eigen)**. |
| Aussehen (beide) | Verzauberungs-Glanz ohne echte Verzauberung **(eigen)**. |
| Admin werden | `/waypointsadmin [on\|off]` (Permission `waypointer.admin.toggle`, Standard OP) oder dauerhaft über `waypointer.admin`. |

## 3. Spielermenüs

### 3.1 Waypoints Menu (Hauptmenü)
1. **Teleport to waypoint**: nur, wenn man private Wegpunkte oder einen Todespunkt hat
2. **Explore public waypoints**: nur, wenn öffentliche Wegpunkte in der Dimension aktiviert sind
3. **Create new waypoint**
4. **Manage my waypoints**: nur, wenn man eigene Wegpunkte hat
5. **My preferences**

Jeder Button lässt sich pro Dimension ausblenden. Content-Text, wenn man keine privaten Wegpunkte hat.

### 3.2 Teleport to waypoint
- Ganz oben der **Todespunkt**, falls vorhanden (siehe 4.2), danach die eigenen privaten Wegpunkte: Icon, Name, Entfernung mit Richtungspfeil bzw. bei anderer Dimension z. B. „(Nether)“. Wegpunkte der aktuellen Welt zuerst.
- Klick startet den Teleport-Countdown.

### 3.3 Explore public waypoints
- **back**, **My favorites ¦ n** (nur mit Favoriten), dann die Featured-Wegpunkte (mit ★), dann die öffentlichen Wegpunkte aller Spieler, neueste zuerst.
- Klick öffnet die **Waypoint info**:
  - Kopfzeile: Name, Ersteller (bzw. „Featured waypoint“), `◆ Teleports ¦ ❤ Favoriten ¦ Restzeit` (bei unbegrenzten „unbegrenzt“)
  - **Visit waypoint**: Teleport mit demselben Countdown wie bei privaten Wegpunkten; Teleports anderer Spieler werden gezählt
  - **Add to favorites** bzw. **Remove from favorites**
  - **back**
- Ist der Wegpunkt inzwischen gelöscht oder abgelaufen, kommt eine Meldung statt des Teleports (auch am Ende des Countdowns).

### 3.4 Create new waypoint **(eigen)**
- Auswahl: Java als Kiste mit 3 Zeilen, in der mittleren Zeile links **Privater Wegpunkt**, rechts **Öffentlicher Wegpunkt** (jeweils mit Zähler `n/Limit`), unten **back**. Bedrock: drei Buttons untereinander.
  - Sind öffentliche Wegpunkte aus, geht es direkt zum privaten Formular (und umgekehrt bei Limit 0 für private).
- **Privat**: „Waypoint name:“ (Vorgabe `waypoint 1`, max. 100 Zeichen, Farbcodes mit `&` erlaubt) und „Waypoint icon:“ (29 Symbole).
- **Öffentlich**: zusätzlich „Öffentlich für:“ mit **1 Tag**, **7 Tage** (vorausgewählt) oder **unbegrenzt**. In Java durchklickbar wie das Icon-Feld.
- Danach Countdown „Creating“ (Standard 15 s, stillstehen). Das Limit wird am Anfang und am Ende geprüft.

### 3.5 Manage my waypoints
- Dieselbe Auswahl wie beim Erstellen: **Private Wegpunkte ¦ n** / **Öffentliche Wegpunkte ¦ n** **(eigen)**.
- Liste der Wegpunkte (bei öffentlichen mit Restzeit). Klick öffnet den Wegpunkt:
  - Kopfzeile: Name, Koordinaten (bei öffentlichen zusätzlich Teleports, Favoriten, Restzeit)
  - **Rename & change icon**
  - **Update coordinates**: aktuelle Position, mit Countdown wie beim Erstellen
  - **Delete waypoint** (mit Ja/Nein-Abfrage)
  - **back**

### 3.6 My preferences
- **Language** (falls Admins den Sprachwechsel erlauben), **Sounds**, **Bold buttons font**, **Slim buttons font** (Buttons ohne Bilder), **Submit**.

## 4. Teleport, Countdown und Effekte

### 4.1 Countdown
- Teleport-, Erstell- und Update-Countdown je 0–999 s pro Dimension (Standard 5 / 15 / 15). Bei 0 sofort, ohne Effekte.
- Stillstehen und online bleiben, sonst Abbruch; optional Abbruch bei Schaden.
- Anzeige über der Hotbar (Actionbar), wahlweise als Titel/Untertitel.
- Lila Partikel um den Spieler und am Ziel, Partikelexplosion am Ende. Statt Kamera-Fade (gibt es in der API nicht): Partikel vor der Kamera, ab 150 Blöcken zusätzlich kurz Blindheit. Alles global schaltbar, Sounds frei wählbar.
- Optionaler Teleport-Cooldown pro Dimension (Standard 0) **(eigen)**.

### 4.2 Todespunkt **(eigen)**
- Nach dem Tod steht ganz oben in „Teleport to waypoint“ ein Todespunkt an der Todesstelle, aus jeder Dimension nutzbar. Zählt nicht zum Limit; ein neuer Tod ersetzt ihn.
- Dauer (Control Panel → General bzw. `death-point.duration`): `0`/`aus` = abgeschaltet, `1`–`999` Minuten (Standard 5), `unbegrenzt` = bis zum nächsten Tod.
- Bei begrenzter Dauer läuft die Restzeit über der Hotbar herunter; im Menü steht keine Zeit (Bedrock-Formulare lassen sich offen nicht aktualisieren).
- Tod im Void: Punkt auf dem höchsten Block der Stelle; gibt es keinen (End-Void), entfällt der Todespunkt.

## 5. Admin: Waypoints Control Panel
- **Addon config**:
  - **General settings**: Item beim ersten Join geben, Item immer zurückgeben, Todespunkt-Dauer, Dimensionsmodus (alle / nur eigene Dimension)
  - **Language settings**: Standardsprache, Sprachwechsel für Spieler erlauben
  - **Öffentliche Wegpunkte** (je Dimension): Hauptschalter, öffentliche Wegpunkte pro Spieler
  - **Countdowns & Limits** (je Dimension): private Wegpunkte pro Spieler, Teleport-Countdown, Erstell-/Update-Countdown, Teleport-Cooldown
  - **Menu buttons** (je Dimension), **Effects**, **Sounds**
- **Manage featured waypoints**: neu anlegen (Name, Icon, Koordinaten, Welt; vorausgefüllt), ansehen, hinteleportieren, umbenennen, hierher verschieben, löschen.
- **Manage players' waypoints**: Online-Spieler → ihre Wegpunkte (öffentliche markiert) → hinteleportieren, umbenennen, löschen; für einen Spieler einen privaten Wegpunkt an der eigenen Position anlegen.
- **Open Waypoints Menu**
- Rechte pro Spieler gibt es nicht im Menü, dafür Permissions (`waypointer.bypass.countdown`, `.cooldown`, `.limit`).

## 6. Technische Abweichungen vom Original
1. **Icons im Text**: Das Original nutzt einen eigenen Font aus seinem Resource Pack. Bedrock-Buttons bekommen stattdessen Vanilla-Texturen, Java-Buttons das passende Item. Dropdown-Einträge sind reiner Text.
2. **Kamera-Fade**: ersetzt wie in 4.1 beschrieben.
3. **Java-Eingaben**: Texteingaben laufen über den Chat (Anvil-GUIs wären versionsabhängig). Dropdowns, Schalter und Slider sind klickbare Items.

## 7. Bewusst entfernt
- Melden von Wegpunkten (Report, View reports, Punish)
- Besucherliste und Blacklist
- Veröffentlichen bestehender Wegpunkte, Republish, Unpublish, freie Dauer-Eingabe, Republish-Cooldown (ersetzt durch öffentliche Wegpunkte mit fester Dauer)
- Kosten/Economy (Gebühren in XP-Leveln oder Scoreboard-Punkten)
- Entsperren des Menü-Items und der Sperrmodus „gar nicht verschiebbar“

## 8. Updates (In-Place)
- Jar ersetzen genügt, siehe README.
- **Umstieg von 1.0/1.1 auf 1.2**: `data.yml` wird beim ersten Start umgewandelt. Davor entsteht das Backup `data.yml.backup-v1`; es wird automatisch gelöscht, wenn die Umwandlung sauber durchlief (keine kaputten Einträge, Datei geschrieben und mit allen Wegpunkten und Spielern wieder lesbar), sonst bleibt es liegen. Liegt schon ein älteres Backup da, bekommt das neue einen Zeitstempel im Namen. Lässt sich kein Backup anlegen, wird `data.yml` gar nicht verändert. Private Wegpunkte bleiben privat. Gerade veröffentlichte Wegpunkte werden aufgeteilt: der private bleibt, dazu entsteht ein öffentlicher mit Restlaufzeit, Teleport-Zahl und Favoriten. Besucherlisten, Blacklists und Meldungen fallen weg.
- `config.yml`: entfernte Einstellungen werden gelöscht, neue ergänzt. Das Limit öffentlicher Wegpunkte wird von 3 auf 5 angehoben, wenn noch der alte Standardwert eingetragen war.

## 9. Datenschutz-Hinweis
`data.yml` enthält Spielernamen, UUIDs, Favoritenlisten und, solange ein Todespunkt besteht, Todesposition und -zeitpunkt. Das sind personenbezogene Daten deiner Spieler.
