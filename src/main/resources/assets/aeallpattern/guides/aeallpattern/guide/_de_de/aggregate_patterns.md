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

Halte ein Aggregat-Muster und rechtsklicke, um sein Verwaltungspanel zu öffnen. Verwende die Tabs, um Rezepte auszuwählen und Kodierungs-Einstellungen zu bearbeiten. Eingaben sind Zutaten, die vom Rezept verbraucht oder benötigt werden; Ausgaben sind die zurückgegebenen Produkte. Die Suche filtert den Katalog, nicht das physische Inventar der Maschine. Die Suche steht standardmäßig auf **Ausgaben**; wähle **Eingaben**, um Rezepte zu finden, die eine Zutat verwenden, oder **Alle**, um beide Seiten abzugleichen. Alle auswählen und Auswahl aufheben wirken auf die aktuellen Suchergebnisse über jede Seite hinweg.

Neue Muster schließen neue Rezepte automatisch ein. Leere die Suche und wähle alle Rezepte ab, um nur ausdrücklich ausgewählte Rezepte freizugeben. Jedes Muster behält seine Auswahl auch dann, wenn ein Rezept vorübergehend fehlt. Bei geänderten Zutaten bleibt die Auswahl erhalten, sofern Typ, Rezept-ID und Ausgaben eindeutig übereinstimmen.

Große Kataloge werden in der Server-Bibliothek gespeichert und in begrenzten Seiten übertragen. Behalte die Welt-/Serverdaten, wenn du einen Spielstand verschiebst, nicht nur den Muster-Gegenstand. Sichere die Welt, bevor du den Mod aktualisierst. Rezept-Auswahlen gehören zu jedem physischen Muster.

Das Deaktivieren eines Rezepts entfernt es aus dem veröffentlichten Katalog. Kodierungs-Optionen wie das Entfernen von Flüssigkeiten, Chemikalien oder Katalysatoren können Muster für die echte Maschine ungeeignet machen: aktiviere sie nur, wenn deine Automatisierung diese Anforderungen separat bereitstellt.

[Zurück zur Übersicht](index.md)

**Eingabe-NBT ignorieren** ist standardmäßig aus. Nur für Verarbeitungs-Item-Eingaben akzeptiert es denselben Gegenstand unabhängig von NBT/Komponenten, einschließlich Namen, Verzauberungen und Schaden. Tatsächlich gelieferte Stapel behalten ihre Daten. Es lockert weder Flüssigkeiten, Chemikalien noch die Validierung von Werkbank-Rezepten und kann eine Maschine nicht zwingen, eine ungültige Zutat anzunehmen. Aktiviere es nur für Maschinen, deren Rezepte diese Varianten akzeptieren. Die Eingabe- und Ausgabe-Optionen sind unabhängig.
