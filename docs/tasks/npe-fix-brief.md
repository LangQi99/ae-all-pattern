# Aufgabe: NPE bei null-Eingaben in `getPossibleInputs()` beheben

Stand: Bug-Bericht AE All Pattern 0.2.9-beta.1 (Forge 1.20.1, AE2 15.4.11, AdvancedAE 1.3.6).
Basis: `mc/1.20.1`. Eigener Branch, nicht auf dem Materialgruppen-Branch.

## Symptom

- `/aeallpattern status` zeigt `degraded=[...AdvPatternProviderLogic: Could not expand aggregate patterns for an Advanced AE provider]`.
- Serverlog:
  `java.lang.NullPointerException: Cannot invoke "appeng.api.stacks.GenericStack.what()" because "possible" is null`
  in `AdvPatternProviderLogic.publish(...)`, aufgerufen aus `AggregatePatternExpander.runCompletions` und `tickServer`.
- Gleiche Ursache beim normalen AE2-Provider: Container-Click wirft `NullPointerException` (`possibleInput` null) in `PatternProviderLogic.wrapOperation$...$aeallpattern$expandAggregatePatterns`.
- Auslöser: Aggregat-Muster mit 13.260 Rezepten. Nach Abschluss der Expansion läuft `updatePatterns` erneut und bricht beim ersten Kind mit null-Eintrag ab.

## Ursache

`IPatternDetails.IInput#getPossibleInputs()` liefert ein `GenericStack[]`, das `null`-Einträge enthalten darf. Die Schleife im Mixin hat keinen Null-Check:

```java
for (var possible : input.getPossibleInputs()) {
    patternInputs.add(possible.what().dropSecondary());   // NPE, wenn possible == null
}
```

Die Exception wird von `CompatLog.warnOnce` gefangen. Folge: `publish` bricht mitten in der Liste ab. Alle Kinder nach dem fehlerhaften Eintrag werden nie veröffentlicht, und Rezepte fehlen still im Netzwerk.

## Betroffene Stellen (vor dem Fix im Code prüfen)

- `mixin/AdvPatternProviderLogicMixin` (`publish`, laut Bericht ca. Zeile 104-105)
- `mixin/PatternProviderLogicMixin` (laut Bericht ca. Zeile 98-99), AE2-Provider
- Identische Kopien laut Bericht: `StablePatternProviderLogicMixin`, `OverloadedProviderPatternCatalogMixin`, `Ae2csIntegratedInterfaceLogicMixin`, `ae/HostPatternListAugmenter`
- Latent: `AggregatePatternDetails` (allMatch über Input-Stacks), `AggregatePatternExpander.consumesDurability`

Alle Stellen per Suche nach `getPossibleInputs()` und `.what()` finden. Jede Stelle, die über `possible` iteriert, braucht den Guard.

## Anforderungen

1. An jeder betroffenen Stelle null-Einträge überspringen: `if (possible == null) continue;`
2. Keine Verhaltensänderung für Nicht-null-Eingaben. Ausgaben und Patterns bleiben gleich.
3. Regressionstest: ein Aggregat-Kind, dessen `getPossibleInputs()` einen `null` liefert. Vorher schlägt er fehl (NPE), nachher läuft er durch und alle Nicht-null-Kinder werden veröffentlicht.
4. Mindestens ein Test für den AE2-Provider-Pfad und einer für den AdvancedAE-Pfad, soweit die Testinfrastruktur das hergibt.

## Constraints

- Nur die oben genannten Mixins und Tests ändern. Keine Umbenennung, keine neuen Abhängigkeiten.
- Anzeigename bleibt "Optimized AE All Pattern", Mod-ID `aeallpattern`.
- Keine Pushes ohne Rückfrage. Lokale Commits sind erlaubt.

## Abnahme

- RED-Lauf vor dem Fix dokumentiert (Test schlägt mit NPE fehl).
- GREEN-Lauf nach dem Fix: `gradlew test --offline --rerun` grün.
- GameTests: `gradlew runGameTestServer --offline` ohne Fehler.

## Nebenbefund (separat, nicht Teil dieser Aufgabe)

`missing=[neoecoae: ...ECOCraftingPatternBusBlockEntityMixin]`: die Neo-ECO-Compat-Schicht ist inaktiv (Injector-Ziel nicht gefunden oder Mixin-Fehler). Das ist nicht die Ursache der NPE, sondern eine eigene Aufgabe.
