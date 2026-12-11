# Design

Current rules, `NonEmptyVec` / `NonEmptySet`. Owner + Emil, 2026-12-10. Story + rejected options →
[design-history.md](design-history.md).

## Types

- `final class NonEmptyVec[+A] private (private[nonempty] val vector: Vector[A]) extends NonEmptyCollection[A]`;
  `final class NonEmptySet[A] private (private[nonempty] val set: Set[A]) extends NonEmptyCollection[A]`
  (invariant, like `Set`). One wrapper object per value.
- `NonEmptyCollection[+A]` (owner, PR #2 round 3) = MARKER, own file: `abstract class NonEmptyCollection[+A]
  private[nonempty] () extends Serializable`, one member `private[nonempty] def elements: Iterable[A]` (wrapped
  vector / set). NO public member, ever (owner: "just a marker"; `ApiCompletenessSpec` pins empty surface). Purpose:
  one signature takes either kind, any elem subtype (covariant, as `Iterable` over invariant `Set`): `flatMap`, `zip`,
  nested `flatten` / `transpose`. Abstract class, NOT trait: `sealed` = same file only → both types + companions in
  one ~900-line file (owner: no); plain trait → outside code defines `elements` publicly (probed: compiles) → empty
  inner → broken invariant. Package-private ctor → outside subclass / abstract subclass / anonymous instance = compile
  err (probed).
- `NonEmptySet` = behavior of `Set(...)` (owner, PR #2 round 3: "must match the behavior of scala Sets created with
  Set.apply"). Wraps ONLY what `Set(...)` builds: `Set1`-`Set4` / `HashSet`. `parse` / `unsafeFrom` rebuild rest
  (sorted, custom equality, `ListSet`, map key sets) → equality, `##`, membership = elements' `==` / `##`, equal sets
  equal hashes. Std ops on those types give those types → invariant holds w/o per-op check.
- Scala callers only (owner, round 3). JVM-public ctor, `assumeNonEmpty` static forwarders, Java deserialization =
  NOT checked for emptiness. No Java-side guards.
- Extends NO collection trait, only own marker: not `Vector` / `Seq` / `Set` / `Iterable` / `IterableOnce` / function
  subtype (owner, PR #2 round 2). Why: std ops traits make `:+` / `+:` / `++` (Seq / Iterable) + Set `+` / `++` /
  `union` / `|` FINAL → result stuck at plain `CC[B]` / `C`, can't narrow; `IterableOnce` companion's deprecated
  `IterableOnceExtensionMethods` re-exposes `isEmpty` / `nonEmpty` / `reduce*Option` (owner: removed = gone, not even
  deprecated). `Serializable` via marker, no methods; values serialize as the opaque ones (std instances) did.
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
  to `NonEmptyCollection`, `zip(NonEmptyCollection)`, receiver-nested `flatten` / `transpose` (extensions, below).
- Removed (meaningless on non-empty) → plain omission → "not a member" compile err: `isEmpty`, `nonEmpty`,
  `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`, `reduceOption`,
  `reduceLeftOption`, `reduceRightOption`. Nothing re-exposes them (no `IterableOnce`, no `Conversion`).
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
- Param names = full words (org naming rule): `function`, `predicate`, `operation`, `initial`, `ordering`, ... not
  std's `f`, `p`, `op`, `z`, `ord`. Type param names follow std.

## Boundaries

- Zero deps beyond Scala std lib. JSON codecs, schema, DB `TypeMapper` → Sky / SEA modules, never here.
- Sky: recognize types natively (schema `minItems`, size constraint annotations, nested elements). SEA: `in` /
  `notIn` overloads w/o empty-collection policy. Both = work in those repos.

## Layout (verified: Scala 3.9.0, app compiler options)

- Members → overloads on a lambda's result type resolve w/o expected type: `A` fixed by class → lambda pre-typed
  (un-ascribed `val x = nev.flatMap(...)`, 2-generator `for`). Same erasure → `@targetName`.
- `flatMap` overloads: `A => IterableOnce[B]` → plain; `A => NonEmptyCollection[B]` → non-empty (either kind;
  covariance widens by expected type: `val all: NonEmptySet[Animal] = nes.flatMap(_ => dogs)`); `A => Array[? <: B] |
  IterableOnce[B]` + `[B >: Char](A => String)` → plain. Wildcard on invariant `Array` → explicit
  `flatMap[AnyVal](_ => ints)`; explicit `flatMap[B]` = std's form. `B >: Char` → `flatMap[Char]` + `Set[AnyVal]`
  expected. Union + `String` overloads needed: overloaded method → Scala converts no lambda result (std's single
  `IterableOnce` signature converts branch by branch). Union = arrays alone + mixed branches (`if (c) Array(n) else
  Nil`); plain collection → `IterableOnce` overload (more specific). `NonEmptyVec.collectionOf` (`private[nonempty]`,
  shared both types + `WithFilter`s) matches union → wrap w/o copy (`ArraySeq.unsafeWrapArray`, `new WrappedString`),
  never rely on implicit conversion. Non-collection → "None of the overloaded alternatives of method flatMap" (pinned).
- `flatten` / `transpose` = ONLY extensions in lib, in companion: result depends on element type; member overloads
  differing only in a context param → "Ambiguous overload" (probed: `using` + `implicit` alike). Class declares NO
  member of either name (would hide them). Nested receiver = ONE block per outer: `NonEmptyVec[NonEmptyCollection[B]]`,
  `NonEmptySet[? <: NonEmptyCollection[B]]` (outer wildcard = own invariance: `NonEmptySet(pens, sheets)` = rows of
  `NonEmptySet[? >: Pen & Sheet <: Pen | Sheet]`) → inner of either kind, both, mixed elem subtypes (as std reads any
  row via covariant `IterableOnce` / `Iterable`). `flatten[C >: B]` / `transpose[C >: B]` → non-empty (std's explicit
  type arg + widening past invariant inner). `transpose` columns = OUTER kind (std `CC[CC[B]]`), rows read in place
  (`transpose[C](using _.elements)`, no intermediate collection of rows). General receiver → plain, evidence
  `A => IterableOnce[B]` / `A => Iterable[B]`. Companion `apply` safe: no extension named `apply` (old trap: extension
  `apply(index)` in companion → `NonEmptyVec(inner)(1)` curried).
- Right-assoc `+:` / `++:` = members (right operand's: `x +: nev` = `nev.+:(x)`). Widen like Vector: `"zero" +:
  numbers` = `NonEmptyVec[Any]`.
- `zip(NonEmptyCollection[B])`: either kind, covariance widens, as `flatMap`.
- `lazyZip` → cast `LazyZip2[A, B, vector.type]` → `LazyZip2[A, B, Vector[A]]` (`Set[A]`): std `this.type` source =
  wrapped instance → `lazyZip(...).map` rebuilds as std collection. Vec: `Vector[A @uncheckedVariance]` (`LazyZip2`
  invariant in source, `A` covariant; source only read + is a `Vector[A]` by Vector covariance). Only cast + only
  `@uncheckedVariance` in lib; comment at site.
- `toList` (both types) = one iterator: `next()` + rest. Never `head` + `tail`: Set `tail` = new set via std factory →
  loses iteration order (PR #2 review).
- `for ... yield` keeps non-empty type (members `map` / `flatMap`). Guard → `withFilter` → own
  `NonEmptyVec.WithFilter[+A]` / `NonEmptySet.WithFilter[A]` EXTENDS std `scala.collection.WithFilter[A, Vector |
  Set]` (std type + `Serializable`, `@SerialVersionUID(1L)`; PR #2 review) → plain results. Its `flatMap`: std's
  `IterableOnce` one keeps JVM name `flatMap`; `NonEmptyCollection` + `Array`-or-collection union + `String`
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
review). `isPublic` = one check for both readers: qualified-private (`private[nonempty]`)
forwarder never counts as offered. `ApiCompletenessSpec`: std − offered − excluded = empty; offered − std = listed
extras exactly (`zip` NonEmptyCollection, `flatMap` to NonEmptyCollection / Array-or-collection union / String,
reasons); exclusions all real + not offered; companion extensions = `{flatten[_], transpose[_]}`; `NonEmptyCollection`
public surface = empty. `equals` / `hashCode()` / `toString()` declared both sides → offered. Fixtures: 2 unary
overloads, 1 forwarded → other missing; 2 `List[String]` / `List[Int]` overloads, 1 forwarded → other missing;
package-private forwarders → nothing offered. Macro traps: `Symbol.info` = `@experimental` → use
`owner.memberType(symbol)`; `Symbol ==` needs local `CanEqual`.
