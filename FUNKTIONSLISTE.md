# Funktions- und Menüliste – Waypointer 1.2.2

Paper-Plugin, funktional angelehnt an das Bedrock-Addon „Multiplayer Waypoint System“ (eigenständige Neuentwicklung ohne Code oder Grafiken des Addons). Alle Menüs gibt es für Bedrock als native Formulare (Geyser + Floodgate) und für Java als Kisten-Menüs, mit denselben Optionen.

Markierung: **(eigen)** = gibt es im Original nicht oder anders.

---

## 1. Grundprinzip
- Zwei Arten von Wegpunkten **(eigen)**:
  - **Privat**: nur für den Besitzer, erscheinen in „Teleport to waypoint“ → privat.
  - **Öffentlich**: für alle Spieler, erscheinen in „Teleport to waypoint“ → öffentlich. Laufzeit 1 Tag, 7 Tage oder unbegrenzt (unter „Manage my waypoints“ änderbar); danach werden sie automatisch gelöscht.
- **Featured-Wegpunkte**: von Admins angelegt, ohne Besitzer, laufen nie ab, stehen in der öffentlichen Liste ganz oben.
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
1. **Teleport to waypoint**: wenn man private Wegpunkte oder einen Todespunkt hat oder öffentliche Wegpunkte in der Dimension aktiviert sind
2. **Create new waypoint**
3. **Manage my waypoints**: nur, wenn man eigene Wegpunkte hat
4. **My preferences**

Jeder Button lässt sich pro Dimension ausblenden. Content-Text, wenn man keine eigenen Wegpunkte hat. Einen eigenen Button „Explore public waypoints“ gibt es nicht mehr **(eigen)**.

### 3.2 Teleport to waypoint
- Auswahl **(eigen)**: Java als Kiste mit 3 Zeilen, in der mittleren Zeile links **Private Wegpunkte ¦ n**, rechts **Öffentliche Wegpunkte ¦ n**, unten **back**. Bedrock: drei Buttons untereinander. Sind öffentliche Wegpunkte in der Dimension aus, geht es direkt zur privaten Liste.
- **Privat**: ganz oben der **Todespunkt**, falls vorhanden (siehe 4.2), danach die eigenen privaten Wegpunkte: Icon, Name, Entfernung mit Richtungspfeil bzw. bei anderer Dimension z. B. „(Nether)“. Wegpunkte der aktuellen Welt zuerst. Klick startet den Teleport-Countdown.
- **Öffentlich**: siehe 3.3.

### 3.3 Öffentliche Wegpunkte
- **back**, **My favorites ¦ n** (nur mit Favoriten), dann die Featured-Wegpunkte (mit ★), dann die öffentlichen Wegpunkte aller Spieler (auch die eigenen), zuletzt öffentlich gewordene zuerst (ein öffentlich gemachter alter Wegpunkt steht also oben).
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
  - nur öffentlich: **Dauer der Veröffentlichung ändern**: 1 Tag, 7 Tage oder unbegrenzt, gerechnet ab jetzt
  - **Update coordinates**: aktuelle Position, mit Countdown wie beim Erstellen
  - privat: **Öffentlich machen** (nur wenn öffentliche Wegpunkte in der aktuellen Dimension erlaubt sind): fragt die Dauer ab (1 Tag, 7 Tage oder unbegrenzt, vorausgewählt 7 Tage) und prüft das Limit öffentlicher Wegpunkte
  - öffentlich: **Privat machen** (mit Ja/Nein-Abfrage): verschwindet aus der öffentlichen Liste und aus den Favoriten anderer Spieler, die Teleport-Zahl wird zurückgesetzt; prüft das Limit privater Wegpunkte (Button fehlt, wenn private Wegpunkte abgeschaltet sind)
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
- Nach dem Tod steht ganz oben in „Teleport to waypoint“ → privat ein Todespunkt an der Todesstelle, aus jeder Dimension nutzbar. Zählt nicht zum Limit; ein neuer Tod ersetzt ihn.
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
- Republish, freie Dauer-Eingabe, Republish-Cooldown (ersetzt durch öffentliche Wegpunkte mit fester Dauer und „Öffentlich machen“ / „Privat machen“)
- Kosten/Economy (Gebühren in XP-Leveln oder Scoreboard-Punkten)
- Entsperren des Menü-Items und der Sperrmodus „gar nicht verschiebbar“

## 8. Updates (In-Place)
- Jar ersetzen genügt, siehe README.
- **Datenformat (`data-version` in `data.yml`)**: 1 = bis 1.1, 2 = 1.2.0, 3 = ab 1.2.1. Neue optionale Felder, die ältere Versionen einfach übergehen können, brauchen keine neue Nummer (z. B. `public-since` ab 1.2.2: Zeitpunkt, seit dem ein Wegpunkt öffentlich ist, nur der jeweils letzte; fehlt es, gilt das Anlegedatum). Hat die Datei eine ältere Nummer, wird sie beim ersten Start einmalig auf das aktuelle Format umgewandelt und mit der neuen Nummer gespeichert; spätere Starts und Updates wandeln sie nicht noch einmal um. Jede ältere Nummer hat ihren eigenen Schritt, deshalb klappen einzelne Updates (1.1 → 1.2.0 → 1.2.1) genauso wie Sprünge (1.1 → 1.2.1). Davor entsteht das Backup `data.yml.backup-v<alte Version>` (z. B. `data.yml.backup-v1`); es wird automatisch gelöscht, wenn die Umwandlung sauber durchlief (keine kaputten Einträge, Datei geschrieben und mit allen Wegpunkten und Spielern wieder lesbar), sonst bleibt es liegen. Liegt schon ein älteres Backup da, bekommt das neue einen Zeitstempel im Namen. Lässt sich kein Backup anlegen, wird `data.yml` gar nicht verändert.
- **Umstieg von 1.1 auf 1.2.1 oder neuer:** Private Wegpunkte bleiben privat. Gerade veröffentlichte Wegpunkte werden zu öffentlichen Wegpunkten ohne Zeitlimit (nicht zusätzlich privat), behalten Teleport-Zahl und Favoriten; die Dauer kann der Spieler unter „Manage my waypoints“ ändern. Abgelaufene Veröffentlichungen bleiben private Wegpunkte. Besucherlisten, Blacklists und Meldungen fallen weg.
- **Umstieg von 1.2.0 auf 1.2.1 oder neuer:** 1.2.0 hatte einen veröffentlichten Wegpunkt in den privaten plus eine öffentliche Kopie aufgeteilt. Solche Paare (gleicher Besitzer, Name, Icon, Welt, exakt gleiche Position, Kopie direkt hinter dem privaten Wegpunkt gespeichert) werden zusammengeführt: Der private Zwilling entfällt, die öffentliche Kopie wird unbegrenzt – auch wenn ihre alte Restzeit schon abgelaufen, sie aber noch nicht gelöscht war. Öffentliche Wegpunkte, die Spieler in 1.2.0 selbst angelegt haben, bleiben unverändert. Grenzen: Kopien, die 1.2.0 nach Ablauf schon gelöscht hat, lassen sich nicht wiederherstellen (der Wegpunkt bleibt privat). Paare, bei denen ein Teil in 1.2.0 umbenannt, mit anderem Icon versehen oder verschoben wurde, werden nicht erkannt; dann bleiben beide stehen.
- **Downgrade:** Eine `data.yml` mit einer neueren `data-version`, als die laufende Version kennt, wird nur gelesen und nicht gespeichert (sonst gingen deren neue Daten verloren). Das Log weist darauf hin. Bei gleicher `data-version` (z. B. 1.2.2 → 1.2.1) wird normal gespeichert; dabei geht nur `public-since` verloren, die öffentliche Liste sortiert dann wieder nach Anlegedatum.
- `config.yml` (`config-version`, ebenfalls Schritt für Schritt): entfernte Einstellungen werden gelöscht, neue ergänzt, eigene Werte bleiben. Das Limit öffentlicher Wegpunkte wird von 3 auf 5 angehoben, wenn noch der alte Standardwert eingetragen war. Der Schalter für den früheren Button „Explore public waypoints“ entfällt; war er in einer Dimension an und „Teleport to waypoint“ aus, wird „Teleport to waypoint“ dort eingeschaltet, damit öffentliche Wegpunkte erreichbar bleiben.

## 9. Datenschutz-Hinweis
`data.yml` enthält Spielernamen, UUIDs, Favoritenlisten und, solange ein Todespunkt besteht, Todesposition und -zeitpunkt. Das sind personenbezogene Daten deiner Spieler.
