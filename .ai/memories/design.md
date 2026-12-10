# Design

Current rules, `NonEmptyVec` / `NonEmptySet`. Owner + Emil, 2026-12-10. Story + rejected options →
[design-history.md](design-history.md).

## Types

- `opaque type NonEmptyVec[+A] = Vector[A]`, `opaque type NonEmptySet[A] = Set[A]` (invariant, like `Set`).
- NO upper bound → not `Vector` / `Set` / `Iterable` subtype. No wrapper class → no boxing.
- 0.1 ships these two only. New type only when real use needs one. `NonEmptyList` never → std `::[A]` covers.

## API

- Every public, non-deprecated `Vector` / `Set` method → extension, same name, best result type:
  - provably non-empty result → non-empty type (`map`, `distinct`, `sortBy`, `appended`, `zipWithIndex`, `scan*`,
    `groupBy` values, `grouped` / `sliding` / `permutations` items, `unzip` parts, ...).
  - may-empty result → plain type (`filter`, `tail`, `init`, `drop`, `take`, `diff`, `patch`, `combinations`,
    `tails`, `inits`, `subsets`, ...).
  - mixed: outer may be empty, inner provably not → plain outer of non-empty (`transpose` of plain rows:
    `Vector[NonEmptyVec[B]]` / `Set[NonEmptySet[B]]`, each column has one element per row).
- Extra overloads, only where they improve result type (names + shapes stay std's): `flatMap(A => NonEmptyX[B])`,
  receiver-nested `flatten` / `transpose` (`NonEmptyX[NonEmptyX[B]]`), `zip(NonEmptyVec | NonEmptySet)`.
- Removed (meaningless on non-empty) → plain omission → "not a member" compile err: `isEmpty`, `nonEmpty`,
  `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`, `reduceOption`,
  `reduceLeftOption`, `reduceRightOption`.
- Not re-declared, already present: `equals` / `hashCode` / `toString` = Any members on every value, runtime =
  Vector / Set impl (`toString` prints `Vector(...)`); an extension of that name = dead code, member wins.
- Not offered (plumbing): `canEqual`, `iterableFactory`, `empty`, `isTraversableAgain`, Vector `className`.
- Source of truth + reasons for both = `ApiCompletenessSpec` exclusion maps.
- Deprecated `Vector` / `Set` methods → not forwarded.
- `toX`: X = own plain counterpart → std type (`NonEmptyVec#toVector: Vector`, `NonEmptySet#toSet: Set`). Else → best
  type (`NonEmptyVec#toSet: NonEmptySet`, `NonEmptySet#toVector: NonEmptyVec`, `toList: ::[A]` on both).
- NO implicit `Conversion` to `Vector` / `Set`, no `into` → consumer calls `.toVector` / `.toSet`.
- Construction: `apply(element, elements*)`; `parse(IterableOnce[A]): Option[...]`; public `unsafeFrom` →
  `IllegalArgumentException` on empty. `private[nonempty] assumeNonEmpty` = unchecked, lib-internal (cross-type
  conversions).
  - Vec: `Vector.from` → `Vector` input reused, no copy (covariant → widening safe).
  - Set: exact-type overloads `parse(Set[A])` / `unsafeFrom(Set[A])` keep instance as-is, sorted / custom-equality sets
    included. `Set` invariant → only at set's own element type. `IterableOnce` overloads = `Set.from` → reuses only
    std unordered sets (`HashSet`, `ListSet`, `Set1`-`Set4`), rebuilds rest w/ plain equality. Rebuild = right when
    widening: `TreeSet[String]` kept as `Set[Any]` → `contains(42)` = `ClassCastException` in its ordering.
  - `NonEmptySet#toSet: Set[A]` = wrapped instance, NO type param (std `toSet[B]` = `Set.from` → rebuilds non-std
    sets). Widen: `toSet.toSet[B]`.
- `CanEqual` given in companion, same type both sides (strict equality; not `Seq` subtype → no std one applies). No
  `NonEmptyVec` vs `Vector` `CanEqual` → compare via `.toVector`.
- Every alphanumeric method taking a parameter = `infix` (extensions + `WithFilter` members): std collections accept
  all infix (`xs map f`, `s union t`); undeclared Scala 3 method infix → warning → err under `-Werror` (PR #2 review).
  Not infix: no params, `()`, first clause `using`. Guard: `ApiSurface.notInfix*` in `ApiCompletenessSpec`.
- Param names = full words (org naming rule): `function`, `predicate`, `operation`, `initial`, `ordering`, ... not
  std's `f`, `p`, `op`, `z`, `ord`. Type param names follow std.

## Boundaries

- Zero deps beyond Scala std lib. JSON codecs, schema, DB `TypeMapper` → Sky / SEA modules, never here.
- Sky: recognize types natively (schema `minItems`, size constraint annotations, nested elements). SEA: `in` /
  `notIn` overloads w/o empty-collection policy. Both = work in those repos.

## Layout (verified: Scala 3.9.0, app compiler options)

- Extensions in nested `object Operations`, exposed `given nonEmptyVecOperations: Operations.type = Operations` (same
  for Set). NEVER directly in companion: extension `apply(index)` there overloads constructor `apply` →
  `NonEmptyVec(inner)(1)` = curried extension → indexes `inner` (PR #2 P1). `ApiCompletenessSpec` asserts companion
  declares no extension. Given → stable object ref → no lazy-val wrapper, static field read per call.
- Opaque type transparent inside `Operations` (nested in companion) → `vector.head` there = `Vector` member, no
  recursion (specs run every forwarder).
- Right-assoc `+:` / `++:` → extension on left operand (`extension [B](element: B) def +: [A <: B](vector:
  NonEmptyVec[A])`). Widens like Vector: `"zero" +: numbers` = `NonEmptyVec[Any]`.
- Overloads differing only in fn result type (`flatMap(A => NonEmptyVec[B])` vs `flatMap(A => IterableOnce[B])`)
  resolve right at call site. Same erasure → `@targetName` on one.
- `lazyZip` → `asInstanceOf` widening `LazyZip2[A, B, this.type]` → `LazyZip2[A, B, Vector[A]]` (`Set[A]`): singleton
  source type = NonEmptyX, no `BuildFrom` → `lazyZip(...).map` wouldn't compile. Only cast in lib; comment at site.
- `NonEmptySet#++` / `concat` = ONE `inline` method, `summonFrom { case (Set[A] =:= Set[B]) => set's own concat; case _ =>
  rebuild }`: exact type → `SetOps.concat` (no rehash, sorted stays sorted), wider → new set. Never 2 extension
  overloads (exact `IterableOnce[A]` + widening `[B >: A]`): same receiver clause → "Ambiguous overload" on widening
  calls (members don't hit this: `A` fixed by receiver). `consumer-check` compiles both expansions.
- `toList` (both types) = one iterator: `next()` + rest. Never `head` + `tail`: Set `tail` = new set via std factory → loses
  iteration order (PR #2 review).
- `for ... yield` keeps non-empty type (extension `map` / `flatMap`). Guard → `withFilter` → own `NonEmptyVec.WithFilter[+A]` /
  `NonEmptySet.WithFilter[A]` (std WithFilter's `map` / `flatMap` / `foreach` / `withFilter`, delegating to std) → plain
  results. Its `flatMap` takes non-empty inner too: std `WithFilter#flatMap` wants `IterableOnce` → guard + non-empty
  generator wouldn't compile (PR #2 review). Same one allocation per guard as std.
- Never add `Conversion` back: ambiguity vs extensions (`head`, `filter`, `toVector`) + removed methods reachable
  again through it.

## Completeness test

`ApiSurface` macro reads `Vector[Element]` / `Set[Element]` public non-deprecated methods + `Operations` extensions as
`name(param types)(...)`: type constructor only (aliases dealiased → `ImpureFunction1` = `scala.Function1`), type params
+ `Element` marker = `_`, opaque = short name, using / implicit + receiver clauses dropped. One entry per overload
(`lengthCompare(scala.Int)` ≠ `lengthCompare(scala.collection.Iterable)`). `ApiCompletenessSpec`: std − offered −
excluded = empty; offered − std = listed extras exactly (`zip(NonEmptyVec)`, `zip(NonEmptySet)`, reasons); exclusions
all real + not offered; companions declare no extension. Fixture: 2 unary overloads, 1 forwarded → only the other
missing. Mutation-checked: removing `corresponds(Seq)` overload alone fails it (old name/arity check: passed).
Macro traps: `Symbol.info` = `@experimental` → use `owner.memberType(symbol)`; `Symbol ==` needs local `CanEqual`.
