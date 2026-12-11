# Design

Current rules, `NonEmptyVec` / `NonEmptySet`. Owner + Emil, 2026-12-10. Story + rejected options →
[design-history.md](design-history.md). Its Decision register = every rejected option, why, reopen condition: check it
BEFORE proposing a change here.

## Types

- `final class NonEmptyVec[+A] private (private[nonempty] val vector: Vector[A]) extends NonEmptyIterableOnce[A]`;
  `final class NonEmptySet[A] private (private[nonempty] val set: Set[A]) extends NonEmptyIterableOnce[A]`
  (invariant, like `Set`). One wrapper object per value.
- `NonEmptyIterableOnce[+A]` (owner, PR #2 round 3), own file: `abstract class NonEmptyIterableOnce[+A]
  private[nonempty] () extends IterableOnce[A] with Serializable`, member `private[nonempty] def elements:
  Iterable[A]` (wrapped vector / set). Purposes: (1) std takes ours wherever it takes `IterableOnce` (`Vector#flatMap`
  result, `List(nev).flatten`, `Vector.from`, `++`, `for` w/ plain first generator) + our own `IterableOnce` params
  take ours (`nev ++ nev`, `sameElements`, `--`); (2) one signature takes either kind, any elem subtype, where
  non-empty arg → non-empty result: `flatMap`, `zip`, nested `flatten` / `transpose`. Public surface = `IterableOnce`'s
  (`iterator`, `knownSize`, `stepper`) + refusals only (`ApiCompletenessSpec` pins both). Abstract class, NOT trait:
  `sealed` = same file only → both types + companions in one ~900-line file (owner: no); plain trait → outside code
  defines `elements` publicly (probed: compiles) → empty inner → broken invariant. Package-private ctor → outside
  subclass / abstract subclass / anonymous instance = compile err (probed). Was `NonEmptyCollection` (marker, no
  `IterableOnce`) for a while in round 3.
- Refusals = `inline def` members calling `compiletime.error` w/ what to use instead. Why: `IterableOnce` companion's
  implicit `iterableOnceExtensionMethods` → deprecated `IterableOnceExtensionMethods` on every `IterableOnce`. Names
  we don't define → reachable. A member (even `inline`) comes before any extension → call on our static type stops at
  ours. On marker (both types + marker-typed values): `isEmpty`, `nonEmpty`, `reduceOption`, `reduceLeftOption`,
  `reduceRightOption`, `toIterator`, `toStream`, `toIterable`, `toTraversable`, `copyToBuffer`, `/:`, `:\`. On
  `NonEmptySet` only: `sameElements` (Set has no member, only the extension; Vec has a real one). Result `Nothing`
  (never compiles at a call; avoids naming deprecated `Stream`). Messages name BOTH replacements: the member (`use
  reduce`) + the `iterator` form for a marker-typed value (`or iterator.reduce on a NonEmptyIterableOnce`), since on
  the marker `reduce` / `to` / `foldLeft` = deprecated extension again (round 4). Literals split w/ `+` (constant).
  Signatures ≥ as permissive as the extension's (else a rejected member call falls to the extension). Works ONLY
  because these names are extension-only in std: no override → no retained runtime copy. Generic code taking plain
  `IterableOnce` → std deprecated extensions run, answer correctly (probed: `isEmpty=false`, `reduceOption=Some`).
  NEVER `inline` error override of an INHERITED concrete member: retained for dispatch → error fires at definition
  (probed) → why full `Seq` / `Set` hierarchy can't refuse.
- `NonEmptySet` = behavior of `Set(...)` (owner, PR #2 round 3: "must match the behavior of scala Sets created with
  Set.apply"). Wraps ONLY what `Set(...)` builds: `Set1`-`Set4` / `HashSet`. `parse` / `unsafeFrom` rebuild rest
  (sorted, custom equality, `ListSet`, map key sets) → equality, `##`, membership = elements' `==` / `##`, equal sets
  equal hashes. Std ops on those types give those types → invariant holds w/o per-op check.
- Scala callers only (owner, round 3). JVM-public ctor, `assumeNonEmpty` static forwarders, Java deserialization =
  NOT checked for emptiness. No Java-side guards.
- Collection traits: `IterableOnce` only (via marker). NOT `Vector` / `Seq` / `IndexedSeq` / `Set` / `Iterable` /
  function subtype (owner, PR #2 rounds 2 + 3). Why: std ops traits make `:+` / `+:` / `union` (Seq), `++`
  (Iterable), Set `++` / `union` / `|` / `+` FINAL, typed `CC[B]` / `C` → stuck at plain type (only sound `CC` = plain:
  `flatMap` / `collect` / `zip` may empty); removed methods = inherited concrete members → can't refuse (see above) →
  callable again; `Vector` sealed → still not a `Vector`. `Seq` / `Set` / `Iterable` params (`union`, `diff`,
  `subsetOf`, `endsWith`, `lazyZip`, `sizeCompare`, ...) still need `.toVector` / `.toSet`. `Serializable` via marker;
  values serialize as the opaque ones (std instances) did.
- `equals` = same type + same elements (wrapped's equality); never equal to plain `Vector` / `Set` (symmetric: std
  `Seq` / `Set` equality rejects non-collections). `hashCode()` = wrapped's. `toString()` = `NonEmptyVec(1, 2)` /
  `NonEmptySet(1, 2)`.
- 0.1 ships these two only. New type only when real use needs one. `NonEmptyList` never → std `::[A]` covers.

## API

- Every public, non-deprecated `Vector` / `Set` method → MEMBER, same name, best result type:
  - provably non-empty result → non-empty type (`map`, `distinct`, `sortBy`, `appended`, `zipWithIndex`, `scan*`,
    `groupBy` values, `grouped` / `sliding` / `permutations` items, `unzip` parts, ...).
  - may-empty result → plain type (`filter`, `tail`, `init`, `drop`, `take`, `diff`, `patch`, `combinations`,
    `tails`, `inits`, `subsets`, ...).
  - mixed: outer may be empty, inner provably not → plain outer of non-empty (`transpose` of plain rows:
    `Vector[NonEmptyVec[B]]` / `Set[NonEmptySet[B]]`, each column has one element per row).
- Extra overloads, only where they improve result type (names + shapes stay std's): `flatMap` + `WithFilter#flatMap`
  to `NonEmptyIterableOnce`, `zip(NonEmptyIterableOnce)`, receiver-nested `flatten` / `transpose` (extensions, below).
- Removed (meaningless on non-empty) → compile err: `headOption`, `lastOption`, `maxOption`, `minOption`,
  `maxByOption`, `minByOption` = plain omission ("not a member"); `isEmpty`, `nonEmpty`, `reduceOption`,
  `reduceLeftOption`, `reduceRightOption` = refusals (std extension has them). Nothing else re-exposes them (no
  `Conversion`).
- Not offered (plumbing): `canEqual`, `iterableFactory`, `empty`, `isTraversableAgain`, Vector `className`.
- Source of truth + reasons for both = `ApiCompletenessSpec` exclusion maps.
- Deprecated `Vector` / `Set` methods → not forwarded.
- `toX`: X = own plain counterpart → std type, wrapped instance, free (`NonEmptyVec#toVector: Vector`,
  `NonEmptySet#toSet: Set`). Else → best type (`NonEmptyVec#toSet: NonEmptySet`, `NonEmptySet#toVector:
  NonEmptyVec`, `toList: ::[A]` on both).
- NO implicit `Conversion` to `Vector` / `Set`, no `into` → consumer calls `.toVector` / `.toSet`.
- Construction: `apply(element, elements*)`; `parse(IterableOnce[A]): Option[...]`; public `unsafeFrom` →
  `IllegalArgumentException` on empty. `private[nonempty] assumeNonEmpty` = unchecked, lib-internal (cross-type
  conversions).
  - Vec: `Vector.from` → `Vector` input reused, no copy (covariant → widening safe).
  - Set: `IterableOnce` only (no `Set[A]` overloads), via private `setOf`: keeps `Set1`-`Set4` / `HashSet` (plain
    equality → sound at any wider type too), rebuilds rest from iterator. NEVER `Set.from` there: keeps `ListSet`
    (never built by `Set(...)`) + map key sets (Scala 3.9: `IntMap` / `LongMap` key set as `Set[Any]` →
    `contains("x")` = `ClassCastException`).
  - `NonEmptySet#toSet[B >: A]: Set[B]` = plain member, `set.toSet[B]` → std `Set.from` → same instance for
    `Set1`-`Set4` / `HashSet`, at own or wider type. NEVER 2 overloads (`toSet` + `toSet[B >: A]`): selection on an
    overloaded nullary method's result (`nes.toSet shouldBe s`, extension call on it) doesn't resolve. No `inline` in
    lib.
- `NonEmptySet#++` / `concat` = 2 member overloads: exact `(IterableOnce[A])` = set's own concat (no rehash) +
  widening `[B >: A](IterableOnce[B])` (`@targetName`) = new set. `A` fixed by class → exact wins by
  specificity, widening call picks other.
- `CanEqual` given in companion, same type both sides. No `NonEmptyVec` vs `Vector` `CanEqual` → compare via
  `.toVector`.
- Every alphanumeric method taking a parameter = `infix` (members, companion extensions, `WithFilter`, `equals` too):
  std collections accept all infix (`xs map f`, `s union t`); undeclared Scala 3 method infix → warning → err under
  `-Werror` (PR #2 review). Not infix: no params, `()`, first clause `using`. Guard: `ApiSurface.notInfix*` in
  `ApiCompletenessSpec`.
- Param names = std's EXACTLY, context params included (`map(f)`, `filter(pred)`, `foldLeft(z)(op)`, `apply(i)`,
  `max(using ord)`, `sum(using num)`, `toMap(using ev)`): owner EXCEPTION to org naming rule for this lib (round 4).
  Why: since `IterableOnce`, a named arg matching no member param falls through to a deprecated
  `IterableOnceExtensionMethods` method (`f`, `p`, `z`, `op`) → `map(f = ...)` = single-use iterator,
  `reduceOption(f = ...)` = bypassed refusal (probed). Std itself has the quirk where its names differ from the
  extension's (`Vector#filter(pred)` vs extension `filter(f)`) → parity. Refusals take the EXTENSION's names (`f`,
  `dest`, `z`, `op`) → named call refused too. Extra overloads take the std method's names. Locals + private names
  stay full words. Gate: `ApiSurface.parameterNames` vs std per entry, extras + refusals + `WithFilter` too.
  Type param names follow std.

## Boundaries

- Zero deps beyond Scala std lib. JSON codecs, schema, DB `TypeMapper` → Sky / SEA modules, never here.
- Sky: recognize types natively (schema `minItems`, size constraint annotations, nested elements). SEA: `in` /
  `notIn` overloads w/o empty-collection policy. Both = work in those repos.

## Layout (verified: Scala 3.9.0, app compiler options)

- Members → overloads on a lambda's result type resolve w/o expected type: `A` fixed by class → lambda pre-typed
  (un-ascribed `val x = nev.flatMap(...)`, 2-generator `for`). Same erasure → `@targetName`.
- `IterableOnce` parts: `iterator` implements abstract; `knownSize` + `stepper` = `override` (std concrete; `using`
  clause overrides std `implicit` one fine). `NonEmptyIterableOnce` overloads (`flatMap`, `zip`) beside `IterableOnce`
  ones: non-empty arg matches both → `NonEmptyIterableOnce` more specific → wins. Nested `flatten` / `transpose`
  beside general (evidence `A => IterableOnce[B]` now found for our rows) → nested receiver more specific → wins.
- EVERY forwarder taking an `IterableOnce` arg passes `NonEmptyIterableOnce.unwrapped(arg)` (ours → wrapped std
  instance): std shares structure only w/ own types (`HashSet#concat` `case hs: HashSet`, `Vector` concat
  `isInstanceOf[Vector]`); wrapper → rehash / copy every element (round 4: 4,096-elem set `++` = 4,096 `hashCode`
  calls; `NonEmptyVec(-1) ++ large` = 610 KB vs 456 B). Same for every `IterableOnce` a std method consumes:
  factories (`parse` / `unsafeFrom` → `Vector.from(unwrapped(...))`, `setOf(unwrapped(...))`), function results
  (`flatMap` + `WithFilter#flatMap` w/ `IterableOnce` result, `collectionOf`), general `flatten` evidence results
  (round 5). New `IterableOnce` entry point → unwrap too. Std receiver (`Vector(0) ++ nev`) can't be helped →
  README: `.toVector` / `.toSet` there.
- `flatMap` overloads: `A => IterableOnce[B]` → plain; `A => NonEmptyIterableOnce[B]` → non-empty (either kind;
  covariance widens by expected type: `val all: NonEmptySet[Animal] = nes.flatMap(_ => dogs)`); `A => Array[? <: B] |
  IterableOnce[B]` + `[B >: Char](A => String | Array[? <: B] | IterableOnce[B])` → plain. Wildcard on invariant
  `Array` → explicit `flatMap[AnyVal](_ => ints)`; explicit `flatMap[B]` = std's form. `B >: Char` → `flatMap[Char]` +
  `Set[AnyVal]` expected. Unions needed: overloaded method → Scala converts no lambda result (std's single
  `IterableOnce` signature converts branch by branch). Arrays / strings alone or on some branches beside collections
  (`if (c) Array(n) else Nil`, `if (s.isEmpty) List('!') else s`). String in its own union: `Char` bound needed only
  there (else `flatMap[Int](... else "x")` unsound); string-free union more specific → array-only lambda keeps `Int`.
  Plain collection → `IterableOnce` overload (most specific). `NonEmptyVec.collectionOf` / `collectionOrString`
  (`private[nonempty]`, shared both types + `WithFilter`s) match unions → wrap w/o copy (`ArraySeq.unsafeWrapArray`,
  `new WrappedString`), never rely on implicit conversion. Non-collection → "None of the overloaded alternatives of
  method flatMap" (pinned).
- SAME RULE for plain ARGUMENTS (round 5): overloaded method → Scala types an arg like `if (c) Array(n) else
  List(m)` on its own (`Array[Int] | List[Int]`), no per-branch conversion; std method w/ single signature converts.
  Every method we overload whose std counterpart is NOT overloaded (`zip` both types, `NonEmptyVec#patch`) gets the
  same two unions (`Array[? <: B] | IArray[B] | IterableOnce[B]`, `[B >: Char](String | Array[? <: B] | IArray[B] |
  IterableOnce[B])`, `patch`: `[B >: A | Char]`). Std itself overloaded (`Set#++` / `concat`, `Vector#corresponds`)
  → std rejects too → parity, no unions. New overload on such a method → add the unions.
- `IArray` in EVERY union (round 6): opaque (`IArray[+T] = Array[? <: T]`) → statically not an `Array`, std converts
  it (`IArray.genericWrapArray`) → `flatMap(_ => frozen)` / mixed branch / guarded generator need it. Type test on
  `IArray` or a union holding it = unchecked warning (err under `-Werror`; probed) → helpers `collectionOf` /
  `collectionOrString` delegate to private `elementsOf(result: Any)`: match `IterableOnce[?]` / `String` /
  `Array[?]` (IArray = array at runtime), casts restore `B` (signatures fixed it). Gate renders it `scala.IArray`
  (`ApiSurface` drops `<file>$package$.` from top-level names).
- `flatten` / `transpose` = ONLY extensions in lib, in companion: result depends on element type; member overloads
  differing only in a context param → "Ambiguous overload" (probed: `using` + `implicit` alike). Class declares NO
  member of either name (would hide them). Nested receiver = ONE block per outer:
  `NonEmptyVec[NonEmptyIterableOnce[B]]`, `NonEmptySet[? <: NonEmptyIterableOnce[B]]` (outer wildcard = own
  invariance: `NonEmptySet(pens, sheets)` = rows of `NonEmptySet[? >: Pen & Sheet <: Pen | Sheet]`) → inner of
  either kind, both, mixed elem subtypes (as std reads any row via covariant `IterableOnce` / `Iterable`).
  `flatten[C >: B]` / `transpose[C >: B]` → non-empty (std's explicit type arg + widening past invariant inner).
  `transpose` columns = OUTER kind (std `CC[CC[B]]`), rows read in place (`transpose[C](using _.elements)`, no
  intermediate collection of rows). General receiver → plain, evidence
  `A => IterableOnce[B]` / `A => Iterable[B]`. Companion `apply` safe: no extension named `apply` (old trap: extension
  `apply(index)` in companion → `NonEmptyVec(inner)(1)` curried).
- Right-assoc `+:` / `++:` = members (right operand's: `x +: nev` = `nev.+:(x)`). Widen like Vector: `"zero" +:
  numbers` = `NonEmptyVec[Any]`.
- `zip(NonEmptyIterableOnce[B])`: either kind, covariance widens, as `flatMap`.
- `lazyZip` → cast `LazyZip2[A, B, vector.type]` → `LazyZip2[A, B, Vector[A]]` (`Set[A]`): std `this.type` source =
  wrapped instance → `lazyZip(...).map` rebuilds as std collection. Vec: `Vector[A @uncheckedVariance]` (`LazyZip2`
  invariant in source, `A` covariant; source only read + is a `Vector[A]` by Vector covariance). Only
  `@uncheckedVariance` in lib; comment at site. Casts in lib: this, `setOf` (kept std set widened), `elementsOf`
  (element type restored after `Any` match). Nothing else casts.
- `toList` (both types) = one iterator: `next()` + rest. Never `head` + `tail`: Set `tail` = new set via std factory →
  loses iteration order (PR #2 review).
- `for ... yield` keeps non-empty type (members `map` / `flatMap`). Guard → `withFilter` → own
  `NonEmptyVec.WithFilter[+A]` / `NonEmptySet.WithFilter[A]` EXTENDS std `scala.collection.WithFilter[A, Vector |
  Set]` (std type + `Serializable`, `@SerialVersionUID(1L)`; PR #2 review) → plain results. Its `flatMap`: std's
  `IterableOnce` one keeps JVM name `flatMap`; `NonEmptyIterableOnce` + `Array`-or-collection + string-or-collection
  overloads `@targetName`. Same one allocation per guard as std.
- Specs assert result types on un-ascribed `val`s too (`val x = ...; val typed: T = x`): ascribed-only specs hid an
  overload ambiguity once.
- Context params = `using` clauses (std: `implicit`). Explicit arg w/o `using` → std warns (3.9, err under app
  `-Werror`), ours fails: `nev.sorted(ord)` = index the sorted vector ("Required: Int"). README documents `using`
  spelling, specs cover it. NEVER `implicit` clauses to mimic std: `-source:future` rejects them.
- Never add `Conversion` back: removed methods reachable again through it.

## Completeness test

`ApiSurface` macro reads `Vector[Element]` / `Set[Element]` public non-deprecated methods vs `NonEmptyX[Element]`
public members + companion PUBLIC extensions, as `name[_](param types)(...)`: every clause in order; type param clause =
one `_` per param (`map[_]`, `toMap[_,_]`); term clause = constructor + normalized type args (aliases dealiased →
`ImpureFunction1` = `scala.Function1`; `A => Boolean` = `scala.Function1[_,scala.Boolean]`), type params + wildcards +
`Element` marker = `_`, union = members joined by ` | `; using / implicit clauses dropped; extension receiver dropped
w/ its `extension [...]` type params (`extension [B](nested) def flatten[C >: B]` = `flatten[_]`, as std `flatten[B]`).
One entry per overload: arity, type args (`flatMap[_](scala.Function1[_,java.lang.String])` ≠
`flatMap[_](scala.Function1[_,scala.collection.IterableOnce[_]])`) AND type param count (Set's exact
`concat(scala.collection.IterableOnce[_])` ≠ widening `concat[_](...)`; same for `++`). Dropping type args once
collapsed overloads + hid the extra `flatMap`s; dropping type param clauses hid a missing widening `concat` (PR #2
review). `isPublic` = one check for both readers: qualified-private (`private[nonempty]`) forwarder never counts as
offered. `publicMethods` keeps `inline` members, std side too (a future std `inline` method must be covered);
spec subtracts our `refusedMethods` from our side (never filter `inline` in the reader: hid std ones, round 4);
`memberNames` = every public name, deprecated + `inline` included. `ApiCompletenessSpec`: std − offered − excluded =
empty; offered − std = listed extras exactly (`zip` NonEmptyIterableOnce, `flatMap` to NonEmptyIterableOnce /
array-or-collection union / string-or-collection union, reasons); exclusions all real + not offered; companion
extensions = `{flatten[_], transpose[_]}`; marker public surface − refusals = `IterableOnce`'s, refusals = expected
set (both types; Set + `sameElements`); param names = std's (members, extras, `WithFilter`) / extension's
(refusals); GUARD: every name of `IterableOnceExtensionMethods` = a member (offered or refused) of each type → new
std extension = gate failure (it caught `/:` + `:\` on first run). `equals` / `hashCode()` / `toString()` declared
both sides → offered. Fixtures: 2 unary overloads, 1 forwarded → other missing; 2 `List[String]` / `List[Int]`
overloads, 1 forwarded → other missing; package-private forwarders → nothing offered; exact + widening `concat`;
public `inline` method counted. Macro traps: `Symbol.info` = `@experimental` → use `owner.memberType(symbol)`;
`Symbol ==` needs local `CanEqual`.
