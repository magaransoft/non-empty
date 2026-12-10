# App Compiler Options

Lib must behave under compiler options consumer apps use (owner 2026-12-10). Full app main set:

```
-deprecation -feature -preview -Xmax-inlines 64 -Yexplicit-nulls -language:strictEquality
-Wunused:all -Wnonunit-statement -Wvalue-discard -Werror
```

- Lib main = this set (+ `-release 21`, as SEA).
- Probes + consumer-shaped checks (API usage, compile-error pins) → FULL main set, never test-relaxed set (apps strip
  `-Wnonunit-statement` / `-Wvalue-discard` from own tests only).
- App set changes → update here + build.
