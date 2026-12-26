# Funktions- und Menüliste – Waypointer (Nachbau „Multiplayer Waypoint System“ für Java/Paper)

Das Plugin hieß zuerst „MPWaypoints“. Beim ersten Start übernimmt es den alten Ordner `plugins/MPWaypoints` und ersetzt alte Menü-Items automatisch.

Quellen: die öffentliche CurseForge-Seite (`multiplayer-waypoint-system-cf`) und die 21 Screenshots/GIFs von modbay.org.
MCPEDL hat den Abruf blockiert (HTTP 403).
Legende: ✅ belegt (Seite oder Screenshot) · ⚠️ nur aus einer Zusammenfassung des hinteren Seitenteils, genauer Wortlaut unbekannt · ❓ nicht dokumentiert, muss noch geklärt werden

---

## 1. Grundprinzip
- ✅ Wegpunkte gelten je Dimension. Anlegen, verwalten und teleportieren geht nur in der Dimension, in der man gerade ist.
- ✅ Jeder Spieler hat ein Limit pro Dimension (Anzeige z. B. `0/5`).
- ✅ Öffentliche Wegpunkte mit Favoritenliste, Besucherstatistik, Blacklist und Meldefunktion.
- ✅ Featured-Wegpunkte, die nur Admins anlegen.
- ✅ Alle Werte sind pro Dimension (Overworld/Nether/End) im Control Panel einstellbar.
- Plugin-spezifisch: `dimension-mode` ALL (Standard, alle Dimensionen) oder WORLD (nur die eigene Dimension, wie im Original).

## 2. Items
| Item | Verhalten |
|---|---|
| ✅ **Waypoints Menu** | Neue Spieler bekommen es beim ersten Join (abschaltbar). Benutzen öffnet das Menü. Immer geschützt: nicht droppbar, nicht in Truhen, kein Drop beim Tod. Den Chat-Befehl `./waypoint-menu` gibt es auch im Plugin, zusätzlich `/waypointmenu`. |
| ✅ **Waypoints Control Panel** | Nur Admins. Öffnet die Admin-Konfiguration. |
| Verschieben (eigene Erweiterung) | Beide Items lassen sich immer frei in Hotbar und Inventar verschieben. Nicht droppbar, nicht in Container, Bundles, Item-Rahmen, Zweithand oder Rüstungsslots. Beim Tod bleiben sie erhalten und kommen an ihren letzten Platz zurück. Keine Einstellung dafür. |
| ❌ Entsperren | Bewusst entfernt: Spieler können das Item nicht entsperren, Admins können das Verschieben nicht abschalten. |
| ✅ Admin werden | Im Original: `/function sirobwaypoints_admin` schaltet den Admin-Status um. Im Plugin: `/waypointsadmin` (Permission `waypointer.admin.toggle`) oder dauerhaft über die Permission `waypointer.admin`. |

## 3. Spielermenüs (Texte und Farben wie auf den Screenshots)

### 3.1 Waypoints Menu (Hauptmenü) ✅
- Content-Text, wenn man keine Wegpunkte hat: „You don't have waypoints in the **Overworld**“ (Dimension in Grün)
- Buttons in dieser Reihenfolge:
  1. **Teleport to waypoint**: nur sichtbar, wenn man Wegpunkte hat
  2. **Create new waypoint ¦ 3/5**: mit Zähler
  3. **Explore public waypoints**: ausgeblendet, wenn das Publishing-System in der Dimension aus ist
  4. **Manage my waypoints**: nur sichtbar, wenn man Wegpunkte hat
  5. **My preferences**
- Jeder Button lässt sich pro Dimension ein- und ausschalten ⚠️

### 3.2 Create new waypoint ✅
- Eingabefeld **„Waypoint name:“**, Vorgabe `waypoint 1`, maximal 100 Zeichen, §-Farbcodes erlaubt
- Dropdown **„Waypoint icon:“**: Standard „No icon“, danach etwa 30 Item-Symbole
- **Submit** startet den Countdown „Creating: ⏱13“. Wer sich bewegt, bricht ab, und der Wegpunkt muss neu erstellt werden.

### 3.3 Teleport to waypoint ✅
- Liste der eigenen Wegpunkte in der Dimension. Pro Eintrag: Icon, Name und rechts Entfernung `15m` mit Kompassrichtung
- Unten der Button **back**
- Klick startet den Countdown „Teleportation: ⏱5“, danach „Teleportation done“

### 3.4 Manage my waypoints ✅
- Liste wie beim Teleport, mit Stift-Symbol. Klick öffnet den Wegpunkt:
  - Kopfzeile: Icon und Name, darunter Koordinaten `117, 83, 163`
  - **Rename & change icon**: dasselbe Formular wie beim Erstellen
  - **Update coordinates**: setzt die aktuelle Position, mit Countdown wie beim Erstellen
  - **Delete waypoint**
  - **back**

### 3.5 Explore public waypoints ✅
- Content-Text, wenn leer: „No one has published any waypoints in the **Overworld** yet“
- Buttons:
  - **back**
  - **My favorites ¦ 1**: nur, wenn man Favoriten hat
  - **My published waypoints ¦ 1/3**
  - danach die öffentlichen Wegpunkte (Featured-Wegpunkte ❓ vermutlich ganz oben)
- Gemeldete Wegpunkte bekommen ein Kothaufen-Icon und einen grauen Namen ✅
- **Waypoint info** (Klick auf einen öffentlichen Wegpunkt):
  - Kopfzeile: Icon und Name, Besitzer mit Kopf-Icon, `Besuche ¦ ❤ Favoriten ¦ ⏱ Restzeit`
  - **Visit waypoint**: Teleport mit Countdown, zählt Besuche, prüft die Blacklist
  - **Add to favorites** bzw. Entfernen
  - **back**
  - **Report**: fragt einen Grund ab, dann Submit. Danach sehen Besucher eine Warnung.

### 3.6 My published waypoints ✅
- Buttons:
  - **back**
  - **Publish new waypoint ¦ 1/3**
  - Liste der eigenen veröffentlichten Wegpunkte, zweizeilig: Name, darunter `◆0 ¦ ❤0 ¦ ⏱6d 23h 59m`
- **Publish new waypoint**: Auswahl eines eigenen Wegpunkts
- **Publish waypoint**: Formular mit Icon und Name, „How long the waypoint will stay published:“, Format `days d hours h minutes m`, Eingabe `7d 0h 0m` (Vorgabe ist das Maximum der Dimension), dann **Submit**
- Klick auf einen veröffentlichten Wegpunkt ❓ (Screenshot fehlt): vermutlich Republish (Ablaufzeit erneuern, rückt nach oben, mit Cooldown), Unpublish und **Manage visitors**
- **Manage visitors** ✅ (nur Bildunterschriften):
  - Liste mit Name, Anzahl der Besuche und Zeit seit dem letzten Besuch
  - Ein Besucher kann mit kurzem Grund auf die Blacklist. Der Grund wird ihm beim Besuchsversuch angezeigt.
  - Die Blacklist gilt pro Wegpunkt, und geblockte Versuche werden gezählt.

### 3.7 My preferences ✅
- Dropdown **Language:**: Sprache, mit Flagge und Übersetzer, sofern Admins Sprachwechsel erlauben
- Schalter:
  - **Sounds (e.g countdown tick)**: Standard an
  - **Bold buttons font**: Standard aus
  - **Slim buttons font**: Standard aus
  - ~~**Unlock "Waypoint Menu" item**~~ – bewusst entfernt (Item ist immer geschützt)
- Zum Schluss **Submit**

## 4. Teleport, Countdown und Effekte ✅
- Countdown für Teleport, Erstellen und Update jeweils 0–999 s pro Dimension. Bei 0 geht es sofort, ohne Partikel und Kamera.
- Man muss stillstehen und online bleiben, sonst bricht der Countdown ab (Schutz gegen Missbrauch im PvP).
- Anzeige: kleines Popup über der Hotbar mit „Icon Name“ und darunter „Teleportation: ⏱5“, im Plugin als Actionbar oder Titel einstellbar.
- Während des Countdowns erscheinen lila Partikel um den Spieler, sichtbar für alle, und auch am Ziel.
- Am Ende: lila Partikelexplosion, lila Kamera-Fade, Teleport, „Teleportation done“.
- Ab 150 Blöcken Entfernung gibt es eine andere Animation (stärkerer Fade, wechselnde Partikel).
- Partikel, Kameraeffekte, lila Fade und Popup-Modus lassen sich global schalten ⚠️. Sounds sind frei wählbar, Lautstärke 0,1–1, Tonhöhe 0,1–5 ⚠️.
- ❓ Ein Teleport-Cooldown ist im Original nicht dokumentiert. Im Plugin ist er optional und steht standardmäßig auf 0.

## 5. Admin: Waypoints Control Panel
- ✅ **Addon config** mit diesen Bereichen:
  - **General settings**: Item beim ersten Join geben
  - **Language settings**: Standardsprache; Spielern den Sprachwechsel erlauben
  - **Publishing system settings**, je Dimension:
    - Hauptschalter
    - Limit veröffentlichter Wegpunkte
    - maximale Veröffentlichungsdauer
    - Republish-Cooldown
  - **Countdowns & Limits**, je Dimension: Wegpunkt-Limit (0 = aus), Teleport-Countdown, Erstell- und Update-Countdown
- ✅ **View waypoints reports**: Liste mit Anzahl, Name und Besitzer
  - Darin: **Visit waypoint**, **Delete reports**, **Punish the owner**
  - Unter Punish: **Unpublish waypoint**, **Delete waypoint** und ❓ weitere Strafen
- ✅ **Manage featured waypoints** → **New featured waypoint**: Name, Icon, Koordinaten und Dimension, meist vorausgefüllt
- ⚠️ Wegpunkte von Online-Spielern ansehen, für sie anlegen, bearbeiten und löschen, ihre Rechte setzen, Button-Schalter pro Spieler
- ❓ Genaue Reihenfolge und Beschriftung der Control-Panel-Menüs: dafür fehlen Screenshots

## 6. Abweichungen, die technisch nicht zu vermeiden sind
1. **Icons im Text**: Das Original zeichnet Symbole (Plus, Herz, Uhr, Kompass …) über einen eigenen Font aus seinem Resource Pack. Den übernehmen wir nicht.
   - Bedrock: Die Buttons bekommen native Bilder aus Vanilla-Texturen. Dropdown-Einträge können nur Text sein, deshalb erscheinen die Wegpunkt-Icons dort als Namen.
   - Java: Das Symbol steckt im Item des GUI-Slots.
   - Optional später: ein **eigenes** Resource Pack über Geyser bzw. den Server, dann wären echte Glyphen möglich.
2. **Kamera-Fade**: Java hat keine Kamera-API. Ersetzt durch lila Partikel vor der Kamera, bei weiten Teleports zusätzlich kurz Blindheit, und Sound. Auf Bedrock gleich (kein Geyser-Kamera-Fade).
3. **„Bold/Slim buttons font“**: Bold über `§l`. „Slim“ ist im Original nicht dokumentiert; umgesetzt als Buttons ohne Bilder.
4. **Java-Eingaben**: Texteingaben laufen über den Chat, weil Anvil-GUIs versionsabhängig wären. Dropdowns, Schalter und Slider sind klickbare Items.

## 7. Ohne Vorlage nach Logik umgesetzt (keine Screenshots vorhanden)
- **Eigener veröffentlichter Wegpunkt:** Republish (mit Cooldown), Manage visitors ¦ n, Unpublish (mit Bestätigung), back
- **My favorites:** Liste wie Explore, mit back
- **Manage visitors** → Besucher → Add to/Remove from blacklist. Der Grund wird per Formular abgefragt und dem Besucher beim Besuchsversuch angezeigt.
- **Report:** Formular mit Grund. Online-Admins werden benachrichtigt, eigene und Featured-Wegpunkte kann man nicht melden.
- **Löschen:** mit Ja/Nein-Abfrage
- **Control Panel:**
  - Addon config, View waypoints reports ¦ n, Manage featured waypoints, Manage players' waypoints, Open Waypoints Menu
  - Addon config enthält General, Language, Publishing, Countdowns & Limits, Menu buttons, Effects und Sounds. Die Einträge, die pro Dimension gelten, fragen zuerst die Dimension ab.
  - Punish the owner: Unpublish, Delete, „alle Wegpunkte des Besitzers unveröffentlichen“ bzw. „löschen“
- **Nicht umgesetzt:** Rechte pro einzelnem Spieler. Dafür gibt es Permissions (`waypointer.bypass.*`).

## 8. Eigene Erweiterungen (nicht im Original)
- **Todespunkt:**
  - Nach dem Tod erscheint ganz oben in „Teleport to waypoint“ ein Wegpunkt „Todespunkt“ an der Todesstelle, mit Entfernung bzw. Dimension. Aus jeder Dimension nutzbar.
  - Zählt nicht zum Wegpunkt-Limit. Ein neuer Tod ersetzt den alten Todespunkt. Teleport mit normalem Countdown und Cooldown.
  - Dauer in einem Feld (Control Panel → General bzw. `death-point.duration`): `0`/`aus` = abgeschaltet, `1`–`999` Minuten, `unbegrenzt` = bis zum nächsten Tod. Änderungen gelten auch für bestehende Todespunkte.
  - Bei begrenzter Dauer läuft die Restzeit über der Hotbar herunter (wie der Teleport-Countdown, der Vorrang hat). Bei „unbegrenzt“ gibt es keinen Countdown.
  - Im Menü selbst steht keine Zeit, weil sich Bedrock-Formulare im offenen Zustand nicht aktualisieren lassen.
  - Tod im Void: Der Punkt wird auf den höchsten Block an dieser Stelle gesetzt. Gibt es dort keinen Block (End-Void), wird kein Todespunkt erstellt.
- **Wegpunkte aller Dimensionen (Standard, `dimension-mode: ALL`):**
  - Abweichend vom Original zeigen alle Listen (Teleport, Verwalten, Explore, Favoriten) die Wegpunkte aller Dimensionen. Man kann z. B. aus der Oberwelt direkt in den Nether teleportieren.
  - Reihenfolge: zuerst die Wegpunkte der aktuellen Welt, dann die übrigen. Bei Wegpunkten in einer anderen Welt steht statt der Entfernung die Dimension, z. B. „(Nether)“.
  - Das Limit zählt alle Wegpunkte zusammen. Standard-Limit jetzt 10 statt 5. Maßgeblich ist das Limit der Dimension, in der man gerade steht; Limit 0 sperrt das Erstellen dort.
  - Countdown und Cooldown richten sich nach der Dimension, in der man steht.
  - Umschaltbar im Control Panel → General oder per `dimension-mode` (`WORLD` = wie im Original nur die eigene Dimension).
  - Bestehende Configs werden einmalig angepasst (config-version 2), aber nur, wenn noch die alten Standardwerte `WORLD` bzw. `5` eingetragen waren.
- **Updatefähig (In-Place-Update):** Jar ersetzen genügt. `config.yml`: neue Einstellungen werden ergänzt, Umbauten über `config-version`. `messages.yml` enthält nur eigene Texte, alle anderen kommen aus dem Jar; `messages-reference.yml` listet alle Texte. Alte Jars derselben/älteren Version und des Vorgängers MPWaypoints werden entfernt.
- **Kosten entfernt:** Die Economy-Funktion des Originals (Gebühren in XP-Leveln oder Scoreboard-Punkten) ist auf Wunsch komplett entfernt.
- **`/waypointsadmin on|off`** und automatischer Entzug des Admin-Status, wenn die Berechtigung fehlt (z. B. nach `deop`).

## 9. Datenschutz-Hinweis
Das Plugin speichert Spielernamen, UUIDs und Besucherprotokolle (wer wann welchen Wegpunkt besucht hat) in `data.yml`. Seit dem Todespunkt-Feature außerdem die letzte Todesposition und den Todeszeitpunkt jedes Spielers, solange der Todespunkt besteht. Das sind personenbezogene Daten deiner Spieler.
