---
navigation:
  title: All Pattern Linker und Binder
  position: 2
  icon: aeallpattern:pattern_linker
item_ids:
  - aeallpattern:pattern_linker
  - aeallpattern:pattern_binder
---

# All Pattern Linker und Binder

Der Linker veröffentlicht **live virtuelle Verarbeitungsschablonen** von unterstützten Maschinenadaptern. Er unterscheidet sich vom Generator, der Rezept-Viewer-Kataloge in physische Aggregat-Muster einliest.

1. Verbinde einen All Pattern Linker mit einem mit Energie versorgten ME-Netzwerk mit einem verfügbaren Kanal.
2. Halte einen All Pattern Binder und **schleiche + rechtsklicke den Linker**, um ihn auszuwählen.
3. Schleiche + rechtsklicke weiterhin unterstützte Maschinen, um sie zu binden. Ein lila Umriss zeigt eine erfolgreiche Bindung an.
4. Stelle die benötigte Energie der Maschine bereit und führe ihre Ausgaben zum Netzwerk zurück.

Der Linker verwendet einen Kanal und 2 AE/t. Er puffert akzeptierte Eingaben, bevor er sie an die gebundene Maschine überträgt. Der Binder ist wiederverwendbar; das Auswählen eines Ankers ermöglicht mehrere aufeinanderfolgende Bindungen.

## Welche Maschinen funktionieren?

Das Binden erfordert einen implementierten Maschinenadapter. Dass die Rezepte einer Maschine in JEI sichtbar sind, bedeutet **nicht**, dass der Linker sie binden kann. Für einen generischen oder benutzerdefinierten Multiblock versuche stattdessen den Generator und einen ME Schablonen-Provider.

Prüfe, dass der Linker online ist, sein Kanal verfügbar ist, die Maschine/der Chunk geladen ist und die konfigurierten Distanz-/Dimensionsregeln die Bindung erlauben.

[Generator-Arbeitsablauf](aggregate_patterns.md) · [Routing](tianshu_router.md) · [Übersicht](index.md)

Rechtsklicke den Linker, um **Blockiermodus** (standardmäßig aus), **Smarte Bündelung** (ein) und **Ausgaben automatisch zurückführen** (ein) zu konfigurieren. Blockieren wartet auf belegte Eingaben / früher versandte Arbeiten; unterstützte Ofen- und Mekanism-Adapter schließen Brennstoff-/Energie- und Ausgabeslots aus. Smarte Bündelung steigert bereits bereitgestellte Aufträge desselben Rezepts von 1 auf 2, 4, bis zu 64 pro Tick und schaltet bei Ablehnung zurück; sie dupliziert weder Materialien noch Ausgaben. Der Blockiermodus hat Vorrang. Das Deaktivieren der automatischen Rückführung lässt neue Ausgaben in der Maschine, also verwende einen anderen Rückweg für den Abschluss des AE-Craftings. Zuvor gepufferte zurückgegebene Gegenstände gehen weiterhin zurück in den ME-Speicher. Wartende Eingaben bleiben bei geänderten Einstellungen erhalten, und die gesamte verwaltete Warteschlange/ausstehende Arbeit ist auf 64 Aufträge begrenzt.
