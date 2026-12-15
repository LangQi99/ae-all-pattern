# Thunderbolt Core origin

This directory is a source snapshot of
<https://github.com/ae2lt/Thunderbolt-Core> at commit
`171a6cba1a5d8d62a0019dd8ff74158344928f54`.

It also backports upstream commit
`7738f44cf9a02bf4d5696daf882f53b49aec5e7c` (lazy initialization for injected
runtime state), which is required for safe AE2 19.2.17 grid merges.

It is retained as a separate Gradle source build and package namespace. The
source and generated binary are licensed under GNU LGPL 3.0; see `LICENSE` in
this directory. Local changes should remain clearly attributable and must not
be relicensed as part of AE All Pattern's MIT-owned source.

## Local modifications (AE All Pattern)

These files differ from the upstream snapshot above. Each change is a
null-entry guard for `IInput#getPossibleInputs()`, which may contain `null`
entries. Behaviour for non-null inputs is unchanged. Upstream should receive
the same fix when this snapshot is next refreshed.

- `src/main/java/com/moakiee/thunderbolt/ae2/batch/ParallelBatchCpuHelper.java`:
  skip null possible entries; take the first non-null key as fallback.
- `src/main/java/com/moakiee/thunderbolt/ae2/crafting/FastCraftingPlanner.java`:
  add `nonNullPossible` helper; use it for the first-entry and template lookups.
- `src/main/java/com/moakiee/thunderbolt/ae2/overload/pattern/Ae2OverloadPatternDetails.java`:
  skip null entries in `collectItemKeys`, `hasItemVariants` and `resolveMatchMode`.
- `src/main/java/com/moakiee/thunderbolt/ae2/overload/pattern/OverloadPatternSupport.java`:
  skip null entries in `firstItemTemplate`.
- `src/main/java/com/moakiee/thunderbolt/ae2/timewheel/Ae2LtTimeWheelCraftingCpuLogic.java`:
  treat a null sole entry as non-exact / skip it.

Fix commit in AE All Pattern: `f18ab89` (branch `fix/npe-null-possible-inputs`).
