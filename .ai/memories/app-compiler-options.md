# App Compiler Options

Lib must behave under compiler options consumer apps use (owner 2026-12-10). Full app main set:

```
-deprecation -feature -preview -Xmax-inlines 64 -Yexplicit-nulls -language:strictEquality
-Wunused:all -Wnonunit-statement -Wvalue-discard -Werror
```

- Lib main = this set (+ `-release 21`, as SEA).
- `consumer-check/` (unpublished sbt project, owner approved 2026-12-10) = home of consumer-shaped checks: app-style
  usage as MAIN code → FULL set, never test-relaxed set (apps + this repo strip `-Wnonunit-statement` /
  `-Wvalue-discard` from tests only). Compiling = the check; nothing runs.
- Probes (scratch scala-cli) → same full set.
- App set changes → update here + `build.sbt`.
