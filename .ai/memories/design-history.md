# Design History

Story behind [design.md](design.md). Current rules live there.

## Decision register — read BEFORE proposing any design change

Owner (2026-12-11): history kept so rejected decisions aren't revisited. Per decision: final choice → rejected
options (why, evidence) → reopen ONLY IF (new fact). Reversal = listed. Proposal matching a rejected option w/o
the reopen fact → don't propose; cite entry. Dated rounds below = full story.

Owner (2026-12-11, end of round 4): design CONVERGED. Final wrapper classes over std instances, one parent
`NonEmptyIterableOnce` (`IterableOnce` + compile-time refusals) = right balance: std compatibility where it takes
`IterableOnce`, useless methods refused; much simpler than the opaque-type version. Later review findings → fixes
within this design; reshape only on a register reopen fact.

1. **Representation** → final class wrapping std instance. Rejected: opaque type + extensions (extension overloads
   don't resolve on lambda result → `flatMap` via type class → lost std `flatMap[B]` + array / string conversion;
   round 2, probed); opaque `<: Vector[A]` (Vector members shadow own `head` / `map`; initial); copy `Vector` /
   `HashSet` impls (~5,000 lines to own + re-sync, Apache headers, `Vector` sealed → still not a `Vector`; round 2).
   Reopen only if: Scala resolves extension overloads on lambda result type.
2. **Std hierarchy** → `IterableOnce` only, via `NonEmptyIterableOnce`. Rejected TWICE (rounds 2 + 3): full `Seq` /
   `IndexedSeq` / `Set` — `:+` / `+:` / `union` (Seq), `++` (Iterable), Set `++` / `union` / `|` / `+` FINAL typed
   `CC[B]` / `C` → plain result (only sound `CC` = plain: `flatMap` / `collect` / `zip` may empty); removed methods =
   inherited concrete members → `inline` error override fails at its definition (probed round 3) → callable again;
   `Vector` sealed. Rejected: `Iterable` (whole method surface, same refusal problem). Reversed: "no collection trait"
   (round 2) → `IterableOnce` (round 3): std couldn't take ours (`Vector(1).flatMap(_ => nev)`, `nev ++ nev` failed);
   refusals made it safe. Reopen only if: std makes those operators non-final AND inherited members become refusable.
3. **Removed methods** → `headOption` / `lastOption` / `maxOption` / `minOption` / `maxByOption` / `minByOption` =
   omitted; `isEmpty` / `nonEmpty` / `reduce*Option` = `inline` refusals. Rejected: narrowed types (`isEmpty: false`,
   `headOption: Some[A]`: `if (nev.isEmpty)` compiles silently; initial); `@deprecated` forwards (owner: "not even
   as deprecated"); reachable via `Conversion` (see 4). Reversed: `inline` `compiletime.error` stubs rejected initially
   (omission sufficed) → adopted round 3, ONLY for names std's deprecated `IterableOnce` extensions would reach. Limit:
   works only for names NOT inherited as members (probed). Reopen only if: never re-expose (owner).
4. **Conversions** → none; `.toVector` / `.toSet`. Rejected: `Conversion` to `Vector` / `Set` + `into` params
   (ambiguous w/ extensions; removed methods reachable through it; initial). Reopen only if: never (owner).
5. **Common parent kind** → abstract class, package-private ctor. Rejected: `sealed` trait (same file only → both
   types + companions in one ~900-line file; owner: no); plain trait (outside code defines `elements` publicly →
   compiles → empty inner; probed). Name: `NonEmptyIterableOnce` (was `NonEmptyCollection` while a pure marker;
   renamed when it became an `IterableOnce`). Its public surface = `IterableOnce`'s + refusals, nothing else.
6. **Taking either non-empty kind** → one `NonEmptyIterableOnce` overload / receiver. Rejected: per-kind overloads
   (every review round found a missing kind or subtype combo in `flatMap` / `zip` / `flatten` / `transpose`).
7. **`NonEmptySet` semantics** → behaves as `Set(...)`: wraps only `Set1`-`Set4` / `HashSet`, rebuilds rest.
   Reversed: round 1 kept sorted / custom-equality instance (exact-type `Set[A]` overloads) → round 3 owner ruling
   (equal sets had different hashes, asymmetric equality; std `TreeSet` same). Rejected: hash by size (all same-size
   sets collide); element-`==` compare while keeping instance (wrappers unequal where wrapped sets equal). Reopen only
   if: owner wants ordering / custom equality kept (would need a separate type, e.g. sorted set).
8. **JVM / Java callers** → Scala callers only, unguarded. Rejected: ctor emptiness check + `readObject` check (round
   3, owner). Reopen only if: Java consumers appear.
9. **`flatten` / `transpose`** → extensions in companion, nested receiver beside general one. Rejected: members
   (overloads differing only in context param = "Ambiguous overload"; probed `using` + `implicit`). Trap avoided: no
   extension named `apply` in companion (curried `NonEmptyVec(inner)(1)`; round 1). Known limit (round 4): nested
   rows take NO explicit row conversion (`flatten[Int](using f)` → "Missing arguments for method apply"): nested
   extension wins on receiver; explicit `using` arg never switches overloads (probed: context clause on nested →
   type mismatch, not fallback); match type on `<:<` vs function stuck (`<:<` is a function). Documented: std
   `flatten(using f)` = `flatMap(f)` (works, plain result), `toVector.transpose(using f)` on Vec /
   `toSet.transpose(using f)` on Set (`NonEmptySet#toVector` = `NonEmptyVec` → nested extension again; round 5).
   Rejected: drop nested non-empty `flatten` / `transpose` (loses non-empty `rows.flatten`). Reopen only if: Scala
   resolves overloads on explicit context args.
10. **`NonEmptySet#toSet`** → plain `set.toSet[B]` (std returns same instance). Rejected: two overloads (`toSet` +
    `toSet[B]`: selection on overloaded nullary result fails); `inline` `summonFrom` (needed only while sorted sets
    were kept; gone round 3); explicit `asInstanceOf` (std route vets it; one cast kept in lib, `setOf`).
11. **`flatMap` overloads** → `IterableOnce` (std signature, JVM name, `WithFilter` override) + `NonEmptyIterableOnce`
    + `Array[? <: B] | IArray[B] | IterableOnce[B]` + `[B >: Char](String | Array[? <: B] | IArray[B] |
    IterableOnce[B])`. Rejected: `FlatMapResult` type class (opaque era; lost std forms); catch-all conversion
    instance (priority games, Scala 3 discourages); plain `Array[B]` overload (invariant, no mixed branches);
    `Char`-fixed string overload (no `flatMap[Char]`, no widening); string-only overload (no string-or-list branches,
    round 4); string in the bound-free union (no `Char` bound → `flatMap[Int](... else "x")` unsound); one union w/
    `Char` bound for all (array of `Int` would infer `AnyVal`).
12. **Context params** → `using`. Rejected: `implicit` clauses mirroring std (`-source:future` rejects).
13. **`Seq` / `Set` / `Iterable`-typed params** (`union`, `diff`, `subsetOf`, `endsWith`, `lazyZip`, ...) → still need
    `.toVector` / `.toSet`. Weighed round 3 before `IterableOnce`: ~40 `NonEmptyIterableOnce` overloads (API bloat,
    std side couldn't match). Not decided as rejected: open as possible follow-up, not in 0.1.
14. **Completeness gate entries** → keep type args, type param clauses, refusals separate, guard over std's deprecated
    extension names, param names vs std. Each detail dropped once hid real gaps (rounds 1-4). Never simplify back.
15. **Parameter names** → std's exactly, context params included; refusals = deprecated extension's names. Owner
    EXCEPTION to org naming rule (no bare abbreviations) for this lib, round 4. Reversed: full words (`function`,
    `predicate`, ...) per org rule, rounds 1-3. Why: w/ `IterableOnce` parent a named arg matching no member param
    falls through to the deprecated extension (`map(f = ...)` = single-use iterator; `reduceOption(f = ...)`
    bypassed refusal). Rejected: rename refusals only (offered methods still fall through); keep + document (named
    calls copied from std code behave differently). Reopen only if: `IterableOnce` parent dropped (then no fallback).

## 2026-12-10 — initial design (owner + Emil)

Origin: apps kept own copies of `NonEmptyVec` / `NonEmptySet` (opaque `<: Vector[A]`, Sky JSON / schema + SEA
`TypeMapper` givens inline). One app dropped its `NonEmptyVec` for `::[A]` only because Sky recognizes `::` (size
annotations apply), not app's own type. Another fell back to `@MinSize(1) Vector[A]` in request DTOs: nested element
types lacked schema given → compile err; no query-string binding.

Rejected, in order:

1. Opaque `<: Vector[A]` bound (drop-in for `Vector` / `Iterable` params). Vector members shadow extensions (Scala 3
   tries extension only when member absent) → no own `head`, no type-keeping `map` → would need suffixed names +
   lint exemption for partial members. → owner w/ Emil: unbounded opaque + full API as extensions.
2. Type-keeping ops under suffixed names (`mapNonEmpty`, `distinctNonEmpty`) vs zero-cost view type → moot after (1).
3. `Conversion[NonEmptyVec[A], Vector[A]]` in companion + consumers typing params `into[Vector[A]]` (`into` stable
   since 3.9.0; type form `into[T]` + `import scala.Conversion.into`). Probe: Conversion + extensions both in implicit
   scope → ambiguous on every extension whose result = Vector member's (`head`, `filter`, `toVector`). Workaround
   found (extensions in nested given class, Conversion in sealed low-priority parent trait; trait doesn't see through
   opaque → conversion body needs top-level unwrap helper, else applies itself). Dropped anyway → (5).
4. Redundant methods narrowed instead of removed: `isEmpty: false`, `headOption: Some[A]`. Probe: `case None` on
   `Some` → "Unreachable case" → err under `-Werror`; but `if (nev.isEmpty)` compiles silent, inferred `val` widens
   literal → `Boolean`. → owner chose removal. Also rejected: `inline def ... = compiletime.error(msg)` stubs,
   `@deprecated` forwards.
5. Removal by omission leaked through Conversion: `nev.isEmpty` → Conversion → Vector's `isEmpty`, feature warning
   only (err only under `-Werror`, msg unhelpful). → owner dropped Conversion + `into`; explicit `.toVector`.

Also weighed: 0.1 scope — `NonEmptyMap`, `NonEmptyString` deferred until needed. `toX` — "always plain std type +
`toNonEmptyX` names" rejected for "best type unless own plain counterpart".

## 2026-12-10 — PR #2 review (Jhin)

- P1: extensions first lived directly in companion. Extension `apply(index)` (Set: `apply(element)`) overloaded
  constructor `apply(element, elements*)` → `NonEmptyVec(inner)(1)` resolved to curried extension, indexed `inner`
  (returned 8 for outer of length 1); `NonEmptySet(inner)(inner)` didn't compile. Owner: option A = all extensions
  into nested `object Operations` via given. Rejected B = only `apply` moved (API split in two places). Side effect:
  `Vector#unapply` forwarded (was excluded: in companion it'd make object an extractor).
- P2 (Set construction): `parse` / `unsafeFrom` / `toSet` all went through `Set.from`, which rebuilds any set not a
  std unordered one → case-insensitive `TreeSet("A")` lost `contains("a")` + identity. Owner: exact-type `Set[A]`
  overloads keep instance; `toSet` drops type param, returns instance. Rejected: keep `toSet[B >: A]` + `inline`
  `summonFrom` (`Set[A] =:= Set[B]` → instance, else rebuild) — machinery for rare widening.
- P2 (`toList` order): `::(set.head, set.tail.toList)` → `tail` rebuilt rest as hash set → `ListMap` key set listed
  `1, 5, 10, 6, ...`. Fix: one iterator, both types (Vec not affected, switched for consistency + no `tail` alloc).
- P2 (`NonEmptySet` `++` / `concat` rehash): forwarders only reached widening `IterableOps.concat[B >: A]` → 1,024-elem
  `HashSet` ++ empty list = 1,024 `hashCode` calls + new set (std: 0, same instance). Tried: add exact
  `IterableOnce[A]` overloads (+ `@targetName`) → widening call `numbers ++ List("four")` = "Ambiguous overload" (both
  extensions share receiver clause). Owner chose A = one `inline` method, compile-time `summonFrom` on
  `Set[A] =:= Set[B]`. Rejected: B = exact-only (widening leaves type via `toSet`), C = `Set.from[B](set).concat` (sound
  reuse of std sets only → `TreeSet` → plain set even at exact type).
- P2 (guard + non-empty generator): `withFilter` returned std `WithFilter[A, Vector]`, whose `flatMap` wants
  `IterableOnce` → `for { x <- nev if p(x); y <- otherNev } yield ...` didn't compile (no guard: fine). Fix: own
  `WithFilter` class per type, `flatMap` overloads mirroring the extension's.
- P2 (`transpose` of plain rows): returned `Vector[Vector[B]]` / `Set[Set[B]]`; each column provably non-empty (one
  element per row, ≥ 1 row) → `Vector[NonEmptyVec[B]]` / `Set[NonEmptySet[B]]`.
- P2 (completeness same-arity): entries were `name/clause sizes` → both `lengthCompare` overloads = one entry; a
  dropped overload passed. Now normalized param types per clause + explicit extras list.
- P3 (infix): extensions lacked `infix` → `nes union s`, `nev contains x` fail under app `-Werror` (std: fine; tests
  hid it via test-only `-Wconf` silence). Fix: `infix` on every alphanumeric method w/ a parameter + macro guard.
- P3 (README `flatMap` cross-kind): `nev.flatMap(n => NonEmptySet(n))` (+ reverse) didn't compile; README promised
  `flatMap` to non-empty collections keeps type. Owner chose cross-kind support over README-only caveat. Adding 3rd
  extension overload exposed pre-existing bug: 2 committed overloads (`NonEmptyVec[B]` / `IterableOnce[B]` result)
  resolved only via expected type → un-ascribed `val x = nev.flatMap(n => ...)` + `val pairs = for (a <- as; b <- bs)
  yield ...` = "Ambiguous overload" (specs always ascribed → hidden). Cause: per-alternative extension type param `A`
  → lambda not pre-typed. Probed: (1) type class `FlatMapResult[Inner, Result]` → all shapes OK, `-source:future` OK;
  (2) implicit value class w/ overloads → OK under app opts, `-source:future` rejects (wants `given Conversion`);
  (3) helper value class w/ overloaded `apply` → infix call warns; (4) owner asked match type → inside companion =
  illegal alias pattern (SIP-56), outside → opaque not provably disjoint → stuck past first case. Owner chose (1).
  Cross-kind nested `flatten` + `WithFilter#flatMap` overloads added (members / no-arg → no ambiguity).
- P3 (explicit ordering): `nev.sorted(Ordering.Int.reverse)` → "Required: Int" (sorted, then `apply(index)`),
  `nes.max(ordering)` → "does not take more parameters"; std `Vector#sorted(ordering)` compiles. Probe: 3.9 warns on
  std form ("Implicit parameters should be provided with a `using` clause") → err under app `-Werror` → apps already
  spell `using`. Owner: README `using` example + specs. Rejected: `implicit` clauses mirroring std (`-source:future`
  rejects `implicit` params).

## 2026-12-10 — PR #2 review, round 2 (Jhin)

- P2 (map key set widening): `IterableOnce` overloads of `parse` / `unsafeFrom` = `Set.from`; Scala 3.9 std keeps map
  key sets too (`MapOps#ImmutableKeySet`) → `parse[Any](IntMap(1 -> "one").keySet)` (+ `unsafeFrom[Any]`, `LongMap`)
  → `contains("other")` = `ClassCastException` (key set asks map's `Int`-typed `contains`). Std's own
  `keys.toSet[Any]` = same bug. Owner: private `setOf` keeps only equality-membership std sets (`HashSet`, `ListSet`,
  `Set1`-`Set4`), else `Set.from(iterator)`. Rejected: always rebuild when widening (loses free `HashSet` widening, no
  safety gain).
- P2 (`toSet` widening): round 1 dropped `toSet`'s type param → `ids.toSet[Any]` + `val all: Set[Any] = ids.toSet`
  stopped compiling (std `Set[Int]`: both fine). Round-1 rejection of `inline` `summonFrom` reversed: same machinery
  already in `++` / `concat`, and documented workaround `toSet.toSet[B]` = std's map key set bug. Owner: `inline
  toSet[B >: A]`, exact → instance, wider → `setOf`. Rejected: docs-only (only safe widening left =
  `NonEmptySet.unsafeFrom[Any](ids.toSet).toSet` detour).
- P2 (array / string callbacks): `Vector(1).flatMap(n => Array(n))`, `Set("abc").flatMap(identity)` compile on std
  (lambda result typed `IterableOnce` → Scala converts); `FlatMapResult` saw raw `Array[Int]` / `String` → "needs a
  function returning a collection". Guarded `WithFilter#flatMap` overloads: same (overloads → no conversion). Owner:
  `Array` + `String` instances per type class, `Array` + `String` overloads per `WithFilter`. Rejected: catch-all
  instance summoning any conversion to `IterableOnce` (priority layering vs `<:<`, Scala 3 discourages user
  conversions; `Array` + `String` = all std converts). `flatten` already fine (implicit `A => IterableOnce[B]` param).
- P2 (`flatMap` element type): (a) `flatMap[AnyVal](n => List(n))` compiled on 1-type-param overloads, not on
  `flatMap[Inner, Result]` ("Not enough type arguments"). Probed 1-arg overload beside type class → wins every call
  w/o type args → breaks non-empty inference. Kept as documented difference (README, `TypeBoundariesSpec` pin):
  give both type args or ascribe. (b) Pre-existing: `val all: NonEmptySet[Animal] = nes.flatMap(_ => dogs)` failed
  (invariant inner tied result elem; msg misleading "needs a collection"); only Set-in-Set (other 3 combos widen via
  covariance), + guarded Set-in-Set + nested Set `flatten`. Fix: `[B, C >: B]` instance / overload, `flatten[C >: B]`
  (Vec nested `flatten` too → explicit `flatten[B]` parity). Applied in auto mode (owner: "same DSL as std, best type").
- Redesign (owner, mid round 2): opaque types + extensions → final wrapper classes + member overloads. Round-2
  threads (explicit `flatMap[B]`, array / string callbacks, `WithFilter` type + serialization) all traced to
  extensions vs members + no inheritance. Owner first asked: copy `Vector` / `HashSet` impls, extend std hierarchy.
  Rejected copy: `Vector` sealed + `private[immutable]` ctor, `HashSet` final → copy still not a `Vector`, `.toVector`
  = full copy; ~5,000 lines (Vector 2,581, HashSet 2,162, ChampCommon 253) to own + re-sync; Apache 2.0 headers +
  NOTICE; non-emptiness = construction + result types, data structure unchanged. Owner chose wrapper over std
  instance. Rejected full hierarchy (`Seq` / `Set` traits): `:+` / `+:` / `++` + Set `+` / `++` / `union` / `|`
  FINAL → plain static types; specs pin them. Rejected `IterableOnce`-only (+ function traits): companion's
  deprecated `IterableOnceExtensionMethods` re-expose `isEmpty` / `nonEmpty` / `reduce*Option` (owner: "not even as
  deprecated"). Result: final class, `Serializable` only. Gone: `FlatMapResult` type class, `Operations` object +
  given, `inline` `++` / `concat`, `[B, C >: B]` (→ `NonEmptySet[? <: B]` wildcard, legal on a class). Kept: `inline`
  `toSet` (overloaded nullary method → selection on result doesn't resolve), extension `flatten` / `transpose`
  (member overloads differing only in context param = ambiguous). Explicit `flatMap[B]` restored (thread 4a). Behavior
  specs passed unchanged, except 2 lines flipped from the two-type-arg workaround.
- P2 (completeness gate overloads): `normalize` dropped type args + extension reader took package-private forwarders →
  fixture `emit(List[String])` + `emit(List[Int])` w/ only a `private[nonempty]` forwarder passed. Fix: keep
  normalized type args, one `isPublic` check for members + extensions. Surfaced the extra `flatMap` overloads (all
  had collapsed into std's `flatMap(scala.Function1)`), now listed w/ reasons.

## 2026-12-11 — PR #2 review, round 3 (Jhin, manual)

- P2 (JVM constructor): Scala `private` ctor + `private[nonempty] assumeNonEmpty` = public in bytecode (companion =
  separate JVM class; ctor can't be name-mangled) → Java `new NonEmptyVec<>(Vector$.MODULE$.empty())` = empty value.
  Java deserialization skips ctor too. Proposed: ctor check + `readObject` check. Owner: won't fix, Scala callers only.
- P2 (`NonEmptySet` hash): case-insensitive `TreeSet("a")` vs `TreeSet("A")` wrapped → equal, different hashes
  (`HashMap` lookup missed), asymmetric vs `NonEmptySet("A")`. Probed: std `TreeSet` identical (ordering inconsistent
  w/ `equals`). Owner: `NonEmptySet` must behave as `Set(...)`, whatever the input. Reverses round-1 ruling (exact-type
  `parse(Set[A])` / `unsafeFrom(Set[A])` kept instance, sorted / custom equality included). Fix: wrap only `Set1`-`Set4`
  / `HashSet`, rebuild rest (`ListSet` too: never built by `Set(...)`); `Set[A]` overloads dropped (redundant →
  `val x: Option[NonEmptySet[Any]] = parse(intKeys)` now compiles); `toSet` = plain `set.toSet[B]` (inline
  `summonFrom` + `@publicInBinary` gone). Rejected: hash by size (all same-size sets collide), compare by element `==`
  while keeping sorted instance (wrappers unequal where wrapped sets equal).
- P2 (nested `transpose` merged rows): `ListSet(1, 2)` + `ListSet(2, 1)` rows in `TreeSet` ordered by `head` → 2 rows;
  `nested.set.map(_.set)` merged them → columns `{1}`, `{2}`; Jhin expected `{1, 2}`. Moot after `Set(...)` fix:
  outer rebuilt → equal rows = 1 row → `{1}`, `{2}` = `Set(Set(1, 2), Set(2, 1)).transpose`. Owner: pin scenario vs
  `Set(...)` + Jhin's `transpose[B](using _.set)` (same result, no intermediate set of sets hashing every row).
- P2 (`flatMap` to strings / arrays vs std): string overload fixed `Char` → `flatMap[Char](w => w)` + `val x:
  Set[AnyVal] = words.flatMap(w => w)` (guarded too) failed; `Array[B]` invariant → `flatMap[AnyVal](_ => ints)` failed
  (both types); mixed branches `n => if (...) Array(n) else List.empty[Int]` → "None of the overloaded alternatives"
  (std converts each branch: single signature). Owner: `[B >: Char]` string overload; `Array[B]` overload → union
  `A => Array[? <: B] | IterableOnce[B]` (`@targetName("flatMapArrayOrCollection")`), `IterableOnce` overload kept
  (std signature, JVM name, `WithFilter` override; more specific → plain collections pick it). Probed under app options
  w/ `-Werror`. Out of scope: guarded generator that is itself `if (...) Array(n) else List(n)` → std fails too (union
  has no `map`). Gate: `ApiSurface.normalize` + `OrType` → `scala.Array[_] | scala.collection.IterableOnce[_]`.
- P2 (`flatten` of mixed-subtype rows): `NonEmptySet(pens, sheets)` (`Pen`, `Sheet` <: `Item`) → rows typed
  `NonEmptySet[? >: Pen & Sheet <: Pen | Sheet]` (invariant); receiver `NonEmptySet[NonEmptySet[B]]` needs one exact `B`
  → `val all: NonEmptySet[Item] = rows.flatten` found no extension (`NonEmptyVec` outer too). Std `Set` invariant too,
  but its `flatten` sees rows via covariant `IterableOnce[B]`. Owner: wildcard receivers on set-inner `flatten`
  (outer `NonEmptySet` wildcard too: invariant). Probed full extension set under app options. `transpose` split to own
  block on old receiver (round-3 thread on `transpose` receivers follows).
- Marker `NonEmptyCollection` (owner, mid round 3): owner asked if common trait over both types simplifies gaps
  (flatMap / zip / flatten / transpose all per inner kind, each round found kind or subtype missing). Probed model:
  one `flatMap` + one `zip` overload, one nested receiver block per companion, covers both kinds, mixed kinds in one
  outer (`NonEmptySet(NonEmptySet(1), NonEmptyVec(2)).flatten`, std `Set(Set(1), Vector(2)).flatten` works), mixed
  subtypes. Owner: marker only, named `NonEmptyCollection` (not `NonEmptyIterableOnce`: re-iterable, no `IterableOnce`
  API). Plain trait leaked (outside code defines `elements` publicly → compiles); `sealed` = same file only. Owner:
  abstract class + package-private ctor (rejected: sealed trait + one ~900-line file for all three).
- P2 (`transpose` gaps): `NonEmptyVec[NonEmptySet]` / `NonEmptySet[NonEmptyVec]` rows had no extension (std
  `Vector(Set(1, 2)).transpose` works); same-kind `transpose` had no type param → `transpose[Int]` failed; no widening
  to `NonEmptySet[NonEmptySet[AnyVal]]`. Fix via marker: `transpose[C >: B]` on one nested receiver per outer, columns
  of outer kind (std `CC[CC[B]]`); Vec rows read in place too. Replaced finding-above wildcard receivers
  (`NonEmptySet[? <: NonEmptySet[? <: B]]`, `NonEmptyVec[NonEmptySet[? <: B]]`) + per-kind `flatMap` / `zip`.
- P3 (gate merged type-param overloads): `ApiSurface` skipped type param clauses → `NonEmptySet` exact
  `concat(IterableOnce[A])` + widening `concat[B >: A](IterableOnce[B])` = one entry (std Set's `SetOps` / `IterableOps`
  pair too) → deleting widening `concat` / `++` passed. Fix: type param clause rendered in place as `[_]` per param;
  extension's own type params dropped w/ receiver. Fixture: exact + widening overloads vs exact-only forwarder. Gate
  then passed unchanged: every member's type param count already = std's.
- `NonEmptyIterableOnce` (owner, end of round 3): neither direction took ours as a collection (`nev ++ nev`,
  `Vector(1).flatMap(_ => nev)`, `List(nev).flatten` all failed; probed). Owner asked: extend `IterableOnce`, refuse
  removed methods via `inline` `compiletime.error` members? Probed: works, since std's `isEmpty` etc. on
  `IterableOnce` = deprecated companion extensions (member shadows; generic `IterableOnce` code still gets std's
  correct answers). Owner then reconsidered full `Seq` / `Set` hierarchy: rejected again, probed — `inline` error
  override of inherited concrete member fails at definition (retained for dispatch) → removed methods callable again;
  `:+` / `+:` / `++` / `union` / `|` / Set `+` final, `CC[B]` / `C` → plain; `Vector` sealed. Owner: rename marker
  `NonEmptyCollection` → `NonEmptyIterableOnce`, extend `IterableOnce`, refusals. Not removed by this: marker +
  non-empty overloads (they make the non-empty RESULT; `IterableOnce` only lets ours be accepted). Gate guard over
  `IterableOnceExtensionMethods` names caught `/:` + `:\` (symbolic, missed by name grep).

## 2026-12-11 — PR #2 review, round 4 (Jhin, manual)

- P2 (named args bypass): `xs.reduceOption(f = add)` = `Some(3)` (refusal param `operation` ≠ extension's `f` →
  member not applicable → deprecated extension); `xs.map(f = _ + 1)` = deprecated extension's single-use iterator
  (2nd traversal empty). Probed: std `Vector` same fallback only where its names differ from extension's
  (`filter(f = ...)` → iterator; `filter(pred = ...)` → member). Owner: option 1 = std param names everywhere
  (naming-rule exception), refusals = extension's names. Rejected: 2 = rename refusals only; 3 = document. Gate:
  `ApiSurface.parameterNames` (term + context clauses, `(using name)`); renames driven by its mismatch list (88 Vec,
  64 Set, 6 refusals, 4 per `WithFilter`). Regression: named refusals (both types + marker receiver), named
  std-spelling calls reach members (`map`, `filter`, `foldLeft`, `indexOf` / `contains`, `max(using ord)`).
- P2 (`flatMap` string on some branches): `Vector("a", "").flatMap(s => if (s.isEmpty) List('!') else s)` compiles
  (std converts each branch); ours: string overload needed every branch a string, array union had no string →
  "None of the overloaded alternatives" (`Array('!')` branch + guarded `NonEmptySet` too). Owner: string-only overload
  → `[B >: Char](A => String | Array[? <: B] | IterableOnce[B])`; bound-free array union kept (more specific →
  array-only lambda keeps `Int`). Probed under app options. Helper `collectionOrString` delegates non-string to
  `collectionOf`, no `@unchecked` needed.
- P2 (explicit row conversion on nested rows): `Vector(row).flatten[Int](using select)` works; ours fails ("Missing
  arguments for method apply": nested extension chosen by receiver, `(using select)` applied to its `NonEmptyVec`
  result). Probed fixes all fail (see register 9). Owner: option 1 = won't fix routing, document `flatMap(f)` /
  `toVector.transpose(using f)` (README, extension comments), pin error + control in `TypeBoundariesSpec` (both types).
- P2 (structural sharing lost): w/ `IterableOnce` parent, forwarders passed wrapper itself → `HashSet#concat` /
  `Vector` concat (shares only w/ `HashSet` / `Vector`) rehash / copy: 4,096-elem set `left ++ left` = 4,096
  `hashCode` calls (std 0); `NonEmptyVec(-1) ++ large` (131,072) = 610,136 B vs 456 B. Owner: `unwrapped` helper in
  every `IterableOnce`-arg forwarder (19 sites); std-receiver direction documented (`.toVector`). Tests: hash count 0
  (set `++` / `concat`), allocation < 64 KB via `com.sun.management.ThreadMXBean` (cancels if unsupported). Both
  verified failing w/ unwrapping disabled (8,190 calls; 610,136 B).
- P3 (gate hid std `inline` methods): round-4 `IterableOnce` change filtered `Flags.Inline` in `publicMethods` for
  every type → a future public `inline` std method would pass unforwarded (fixture: `inline def positions` vs empty
  trait = no diff). Fix: reader keeps `inline`; spec subtracts `refusedMethods` on our side + marker. Fixture pinned.
- P3 (refusal advice + stale scaladoc): on `xs: NonEmptyIterableOnce[Int]`, advised `reduce` / `to(Iterable)` /
  `foldLeft` = deprecated extensions (fail under `-Werror`; probed); class docs still said "no collection trait" /
  marker "brings no method". Owner: messages name member + `iterator.X` form for the marker; docs rewritten. Pins +
  control (real calls in `TypeBoundariesSpec`, which compiles w/ `-deprecation -Werror`).

## 2026-12-11 — PR #2 review, round 5 (Jhin, auto mode)

Owner: auto mode w/ Jhin up to 10 re-reviews; stop on CLEAN, disagreement, or 10 w/o CLEAN.

- P2 (`patch` w/ non-empty replacement): `NonEmptyVec(1, 2).patch(0, NonEmptyVec(9), 2)` typed `Vector`; replacement
  elements always inserted → never empty. Fix: `patch[B >: A](from, other: NonEmptyIterableOnce[B], replaced):
  NonEmptyVec[B]` (no `@targetName`: erasure differs), Vec-only gate extra (Set has no `patch`). Only method where a
  non-empty ARG (not receiver) guarantees the result. Tests vs `Vector.patch`: negative / in-range / oversized.
- P3 (factories + `flatMap` copy wrappers): `parse` / `unsafeFrom` of a `NonEmptySet` (4,096 keys) rehashed all
  keys, new set; of a `NonEmptyVec` copied; `NonEmptyVec(1).flatMap(f)` w/ `f: Int => IterableOnce[Int]` returning a
  wrapped 131,072-elem vector = 609,848 B vs 1,656 B. Fix: `unwrapped` at factories, general `flatMap` (members +
  `WithFilter`s), `collectionOf`, general `flatten`. Tests: identity reuse + 0 `hashCode` calls; allocation bound for
  `flatMap`; each verified failing w/ unwrapping off (8,192 calls; 610,160 B).
- P3 (README transpose workaround on sets): `rows.toVector.transpose(using f)` fails for `NonEmptySet` rows of
  `NonEmptyVec` (`toVector` = `NonEmptyVec` → nested extension again). Fix: README names `toVector` on a Vec,
  `toSet` on a Set; register 9 too. Control: Jhin's `NonEmptySet[NonEmptyVec]` case via `toSet` + pinned `toVector`
  error.

## 2026-12-11 — PR #2 review, round 6 (Jhin, auto mode, re-review 1 of 10)

- P2 (mixed-branch args on overloaded `patch` / `zip`): `NonEmptyVec(0).patch(0, if flag then Array(1) else
  List(2), 1)` broke when round 5 overloaded `patch` (E134; arg typed as union before choosing); `zip` (both
  types, overloaded since round 2) same, string branch too. Probed: std rejects the same on its own overloaded
  `Set#++` / `concat`, `Vector#corresponds` → parity there. Fix: `flatMap`'s two unions on `zip` + `patch`
  (`@targetName`, `patch` string union `[B >: A | Char]`); gate extras (`patch` ones Vec-only). Consumer check pins
  plain result for mixed args, non-empty for non-empty ones.

## 2026-12-11 — PR #2 review, round 7 (Jhin, auto mode, re-review 2 of 10)

- P2 (`IArray` operands): `NonEmptyVec(1).flatMap(_ => frozen)`, `patch` / `zip` w/ `if (flag) frozen else
  List(2)`, guarded `IArray` generator → E134; std accepts (`IArray` opaque, own conversion). Fix: `IArray[B]` in every
  union; helpers match as `Any` (type test on opaque `IArray` = unchecked warning, probed) → new documented cast.
  Gate normalizer drops `<file>$package$.` (`scala.IArray`). Tests both types + consumer check.
