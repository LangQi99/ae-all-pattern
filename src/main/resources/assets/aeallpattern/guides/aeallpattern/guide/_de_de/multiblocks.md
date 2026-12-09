---
navigation:
  title: Multiblöcke und Fehlerbehebung
  position: 4
---

# Multiblöcke und Fehlerbehebung

## Masterful Machinery

Schleiche + rechtsklicke einen **Controller-Block** mit dem Generator, nicht einen Eingabe-Port, ein Gehäuse oder ein Blaupausen-Symbol. Ein JEI-Kategorie-Symbol ist nur Grafik und nicht unbedingt eine registrierte Workstation.

Die Integration löst die Struktur-/Controller-Zugehörigkeit auf, statt anhand des Symbols zu raten. Wenn ein Controller zu mehreren Strukturen gehört, müssen deren Verarbeitungsrezepte erfasst werden, ohne nicht verwandte Maschinen einzubeziehen. Die Strukturdefinitionen und Rezepte deines Packs müssen zuerst erfolgreich geladen werden.

Dies betrifft die **Erzeugung von Aggregat-Mustern**, nicht die automatische Linker-Unterstützung. Verbinde den ME Schablonen-Provider mit den tatsächlichen Eingabe-Ports und führe fertige Ausgaben zurück zu AE. Stelle Energie, besondere Ressourcen und Multiblock-Bildungsanforderungen bereit.

## Keine Rezepte oder unvollständige Muster?

- Warte, bis die Welt und der Rezept-Viewer vollständig geladen sind.
- Prüfe, dass der Controller und seine Rezepte in diesem Pack existieren.
- Verifiziere die erzeugten Eingabe-/Ausgabemengen gegen die Maschine.
- Nicht jeder benutzerdefinierte Zutatentyp kann als AE-Schlüssel dargestellt werden. Energie, Mana, Hitze, Zufallsergebnisse und wiederverwendbare Werkzeuge benötigen möglicherweise besondere Behandlung.
- Prüfe die Kodierungs-Optionen, bevor du annimmst, dass ein fehlendes Rezept ein Erkennungsproblem ist.
- Nach dem Ändern von Pack-Skripten lade neu/starte neu, wie vom Maschinen-Mod verlangt.

Bei Abstürzen füge **logs/latest.log** des fehlgeschlagenen Laufs und den Absturzbericht sowie Minecraft-, Loader- und Mod-Versionen bei. Sichere den Spielstand, bevor du Updates testest.

[Generator-Arbeitsablauf](aggregate_patterns.md) · [Übersicht](index.md)
