---
navigation:
  title: Tianshu-Muster-Router
  position: 3
  icon: aeallpattern:tianshu_pattern_selector
item_ids:
  - aeallpattern:tianshu_pattern_selector
---

# Tianshu-Muster-Router

Der Router wählt eine Rezeptroute, wenn mehrere Muster denselben Gegenstand produzieren. **Er ist keine Fertigungs-CPU, kein ME Schablonen-Provider und keine Maschine.** Behalte deine gewöhnliche AE2-Fertigungs-CPU und deine Produktionsmaschinen.

1. Verbinde den Router mit demselben ME-Netzwerk und stelle sicher, dass er online ist.
2. Rechtsklicke den Router, um die Standard-Routing-Präferenzen des Netzwerks zu bearbeiten.
3. Fordere einen Gegenstand in einer ME-Fertigungskonsole an. Der Crafting-Bestätigungsbildschirm bietet temporäre Präferenzen für diesen Auftrag.

Machbarkeit kommt immer zuerst. Andere Präferenzen können kürzere Abhängigkeitsketten, mehr verfügbare Materialien, höhere Ausgabe pro Durchlauf oder weniger Warten auf beschäftigte Maschinen bevorzugen. Ordne diese Präferenzen nach Bedarf neu, kehre sie um oder deaktiviere sie.

Aggregat-Muster haben standardmäßig Priorität -1, sodass manuell kodierte Muster mit Priorität 0 Vorrang haben.

## Erweiterte Qualifikationen

Unabhängige Nebenprodukt-Aufträge sind standardmäßig aus. Ihre Aktivierung kann ein teures Rezept starten, nur um eine sekundäre Ausgabe zu erhalten.

Verstärkungszyklen behandeln direkte Gewinnschleifen. Sie benötigen weiterhin einen echten Startwert; der Router kann das Ausgangsmaterial nicht aus dem Nichts erzeugen.

Falls die Routing-Steuerungen fehlen, prüfe, dass der Router im selben Netzwerk online ist. Der Router stellt selbst keine Maschinenrezepte bereit: verwende physische Muster oder eine unterstützte Linker-Bindung.

## Kurze Meldung statt Fehlliste

Kann ein Auftrag nicht hergestellt werden, listet AE2 alles auf, was fehlt. Der Listenknopf links neben dem Bestätigungsbildschirm ersetzt diese Liste durch einen Satz wie *Nicht genug Rohstoffe für 64× Eisenbarren*. Ein weiterer Klick zeigt die Liste wieder. Der Knopf funktioniert auch ohne Router, ist anfangs aus und ändert nur deine eigene Anzeige.

[Übersicht](index.md)
