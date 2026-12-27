---
navigation:
  title: Generator und Aggregat-Muster
  position: 1
  icon: aeallpattern:all_pattern_generator
item_ids:
  - aeallpattern:all_pattern_generator
  - aeallpattern:aggregate_pattern
---

# Generator und Aggregat-Muster

1. Installiere JEI oder EMI mit TooManyRecipeViewers auf dem Client.
2. Halte einen All Pattern Generator und **schleiche + rechtsklicke die Maschine/den Controller**.
3. Lege das resultierende Aggregat-Muster in einen ME Schablonen-Provider oder ein unterstütztes Anbieter-Addon.
4. Versorge die Maschine mit Energie und richte ihre Item-/Flüssigkeits-Ein- und -Ausgänge ein. Führe fertige Produkte zum ME-Netzwerk zurück.

Fertigungsschablonen verwenden einen Molekularassembler. Verarbeitungsschablonen benötigen weiterhin die tatsächliche Maschine; das Erzeugen eines Musters baut oder versorgt sie nicht.

## Einen Katalog verwalten

Halte ein Aggregat-Muster und rechtsklicke, um sein Verwaltungspanel zu öffnen. Verwende die Tabs, um Rezepte auszuwählen und Kodierungs-Einstellungen zu bearbeiten. Eingaben sind Zutaten, die vom Rezept verbraucht oder benötigt werden; Ausgaben sind die zurückgegebenen Produkte. Die Suche filtert den Katalog, nicht das physische Inventar der Maschine. Die Suche steht standardmäßig auf **Ausgaben**; wähle **Eingaben**, um Rezepte zu finden, die eine Zutat verwenden, oder **Alle**, um beide Seiten abzugleichen. Jeder Klick auf eine Rezept-Kachel schaltet das Rezept an oder aus. Weicht der neue Zustand vom Ergebnis der Regeln ab, wird die Kachel von Hand gepinnt; wirkte ein Pin den Regeln entgegen, hebt der Klick ihn auf und die Kachel folgt wieder den Regeln. Der Knopf **Manuell zurücksetzen** hebt alle Pins auf, bei aktiver Suche nur die der Treffer.

Große Kataloge werden in der Server-Bibliothek gespeichert und in begrenzten Seiten übertragen. Behalte die Welt-/Serverdaten, wenn du einen Spielstand verschiebst, nicht nur den Muster-Gegenstand. Sichere die Welt, bevor du den Mod aktualisierst. Rezept-Auswahlen gehören zu jedem physischen Muster.

Das Deaktivieren eines Rezepts entfernt es aus dem veröffentlichten Katalog. Kodierungs-Optionen wie das Entfernen von Flüssigkeiten, Chemikalien oder Katalysatoren können Muster für die echte Maschine ungeeignet machen: aktiviere sie nur, wenn deine Automatisierung diese Anforderungen separat bereitstellt. Lass laufende Herstellungsaufträge fertig werden, bevor du Rezepte, Regeln oder Einstellungen eines Musters änderst: Alle seine Rezepte werden neu veröffentlicht, und ein laufender Auftrag kann sein Muster verlieren.

### Eine Zutat wählen

Manche Rezepte nehmen mehrere Gegenstände an, zum Beispiel beliebige Bretter. Rechtsklicke die Rezept-Kachel: Das Fenster zeigt über den Optionen die Zutaten, und eine Zutat mit hellem Rahmen und Pfeil erlaubt mehrere Gegenstände. Klicke sie an, wähle **Dieses Rezept** oder **Ganzes Muster** und klicke auf den gewünschten Gegenstand. **Speichern** legt die Wahl im Muster-Gegenstand ab, jedes Muster hat also seine eigene.

Die Wahl für das Rezept geht vor der Wahl für das ganze Muster, und beide gehen vor der Server-Liste unten. Wählst du mehrere Gegenstände für das ganze Muster, verwendet ein Rezept den zuletzt gewählten, den es akzeptiert. **Automatisch** entfernt eine Wahl, dann entscheidet die nächste Stufe. Mit Gegenstands-Ersetzung nimmt AE den gewählten Gegenstand zuerst und darf weiter die anderen verwenden. Ohne Ersetzung verwendet das Rezept nur den gewählten Gegenstand, auch in Maschinen. Lass laufende Aufträge eines Rezepts fertig werden, bevor du seine Zutat änderst.

### Bevorzugte Zutaten

Ohne Wahl bestimmt die Server-Einstellung `aggregatePattern.ingredientPreference` für alle Muster, welcher Gegenstand vorne steht. Standardmäßig gehen Vanilla-Gegenstände vor; aus beliebigem Glas wird also einfaches Glas. Passen mehrere Gegenstände zum selben Eintrag, zählt die Reihenfolge im Tag oder in der eingelesenen Liste. Ergänze eine Mod-ID wie `ae2` oder eine Gegenstands-ID wie `minecraft:birch_planks`. Gegenstands-IDs gehen vor Mod-IDs, danach zählt der frühere Eintrag. Passt kein Eintrag, steht meist die alphabetisch erste ID vorne. Der Verwaltungsbildschirm zeigt den verwendeten Gegenstand.

Mit Gegenstands-Ersetzung nimmt AE den vorderen Gegenstand zuerst und stellt ihn her, wenn nichts auf Lager ist. Ohne Ersetzung verwenden Werkbank-, Steinsäge- und Schmiedetisch-Rezepte nur diesen. Maschinen-Rezepte nehmen weiter jeden aufgeführten Gegenstand an, außer du wählst einen aus.

Lass laufende Herstellungsaufträge fertig werden, bevor du die Liste änderst. Muster mit geändertem ersten Gegenstand werden neu veröffentlicht, und ein laufender Auftrag kann sein Muster verlieren.

### Rezeptmengen-Regeln

Drei optionale Regeln bereinigen die Rezeptmenge eines Musters. Alle sind standardmäßig aus und werden pro Muster in dessen Einstellungen gesetzt (auch auf der Einstellungsseite des Auswahlbildschirms).

- **Umkehrbare Rezepte**: *Aus*, *Kompression behalten* oder *Beide entfernen*. Ein exaktes Umkehrpaar wie 9 Barren zu 1 Block und 1 Block zurück zu 9 Barren gilt als umkehrbar, auch wenn ein Rezept mehrere Varianten des Blocks annimmt, etwa durch Meißel-Mods. *Kompression behalten* behält die Viele-zu-eins-Richtung; 1-zu-1-Paare entfernt nur *Beide entfernen*, reine Variantenwechsel nie.
- **Doppelte Rezepte zusammenfassen**: Rezepte mit identischen Ein- und Ausgaben, aber verschiedenen IDs werden zusammengeführt; das mit der kleinsten Rezept-ID bleibt.
- **Rezepte mit versteckten Items überspringen**: überspringt Rezepte, deren Ausgabe in JEI versteckt ist oder bei denen ein ganzer Eingabeslot versteckt ist. Nur für Muster aus einem JEI-Scan.

Die Regeln greifen nach deiner Auswahl und den Schaltern pro Rezept, bei jeder Expansion des Musters, und überstehen daher Rezept-Reloads. Längere Zyklen (3 oder mehr Rezepte) werden nur gezählt, nie entfernt. Eine Statuszeile in den Einstellungen zeigt entfernte Rezepte und längere Zyklen; ausgeschlossene Rezepte im Auswahlbildschirm sind abgedunkelt, der Tooltip lautet z. B. „Durch Einstellung ausgeschlossen: Duplikat“. Pattern Linker und verpackte Maschinenbindungen wenden diese Regeln noch nicht an.

### Regeln-Reiter

Dritter Reiter des Verwaltungspanels. Eine Regel ist eine Suchanfrage plus ein Bereich (**Ausgaben**/**Eingaben**/**Alle**, Standard **Ausgaben**) plus eine Aktion: **Ausschließen** (passende Rezepte werden nicht veröffentlicht) oder **Optionen setzen** (passende Rezepte erhalten eigene Kodierungs-Optionen; jeder Schalter hat *Standard* (angezeigt als –), *An* und *Aus*, *Standard* übernimmt die Muster-Einstellung).

Die Anfragesyntax entspricht der Suche: `@mod` (Mod), `$tag` (Tag, Teilwort), `=id` oder `#id` (Registrierungs-ID), `!` verneint, mehrere Wörter müssen alle passen. Neu: `*` im Tag, z. B. trifft `$*/copper` `forge:ingots/copper`, `forge:nuggets/copper` usw., aber nicht `forge:ingots/copper_alloy` (mit `*` muss der ganze Tag passen).

Jede Regel zeigt live, wie viele Rezepte ihre Anfrage trifft. Regeln lassen sich bearbeiten, löschen und mit Pfeilen umsortieren; maximal 32 Regeln pro Muster. Der Knopf **Suche → Regel** im Reiter **Muster** übernimmt die aktuelle Suche als neue Regel.

Um nur wenige Rezepte zu veröffentlichen, füge eine **Ausschließen**-Regel mit der Anfrage `=` hinzu, die jedes Rezept trifft, und klicke dann die gewünschten Kacheln an. Ein Pin von Hand geht vor der Regel, und Rezepte, die später dazukommen, bleiben aus.

Ein Rechtsklick auf eine Kachel öffnet die Zutaten und Optionen nur für dieses Rezept.

Vorrang: Pin von Hand > Ausschließen-Regel > veröffentlicht. Pro Schalter gilt: Rezept-Option > letzte passende Regel mit **Optionen setzen** in der Liste > Muster-Einstellung.

Regeln gelten bei jedem Expandieren, also auch für Rezepte, die nach einem Reload oder Pack-Update dazukommen. Die Rezeptmengen-Regeln (umkehrbar/doppelt/versteckt) laufen danach und bleiben für das ganze Muster gleich.

Kachel-Markierungen: rote Ecke = durch Regel ausgeschlossen, Punkt oben links = von Hand gepinnt, Punkt unten links = eigene Optionen oder eine eigene Zutat; der Tooltip nennt die entscheidende Regel. Alte Muster: die bisherige Auswahl wird beim ersten Laden in Pins übernommen, und Klicks auf Kacheln schalten Rezepte wie bisher um. Neue Rezepte, die später dazukommen, folgen den Regeln; früher blieben sie in Mustern aus, bei denen du alles abgewählt und dann einzelne Rezepte aktiviert hattest. **Manuell zurücksetzen** entfernt auch die übernommenen Pins, sodass die Regeln voll greifen.

[Zurück zur Übersicht](index.md)

**Eingabe-NBT ignorieren** ist standardmäßig aus. Nur für Verarbeitungs-Item-Eingaben akzeptiert es denselben Gegenstand unabhängig von NBT/Komponenten, einschließlich Namen, Verzauberungen und Schaden. Tatsächlich gelieferte Stapel behalten ihre Daten. Es lockert weder Flüssigkeiten, Chemikalien noch die Validierung von Werkbank-Rezepten und kann eine Maschine nicht zwingen, eine ungültige Zutat anzunehmen. Aktiviere es nur für Maschinen, deren Rezepte diese Varianten akzeptieren. Die Eingabe- und Ausgabe-Optionen sind unabhängig.
