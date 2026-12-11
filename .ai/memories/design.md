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
- Extra overloads, only where they improve result type (names + shapes stay std's): receiver-nested `flatten`
  (`NonEmptyX[NonEmptyVec[B]]` + `NonEmptyX[NonEmptySet[B]]`, both kinds) / `transpose` (`NonEmptyX[NonEmptyX[B]]`),
  `zip(NonEmptyVec | NonEmptySet)`, `WithFilter#flatMap` per inner kind. `flatMap` itself = type class, below.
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
    included. `Set` invariant → only at set's own element type. `IterableOnce` overloads = private `setOf` → keeps
    only sets w/ plain-equality membership (`HashSet`, `ListSet`, `Set1`-`Set4`: sound at any wider type), rebuilds
    rest from iterator. Rebuild = right when widening: `TreeSet[String]` kept as `Set[Any]` → `contains(42)` =
    `ClassCastException` in its ordering. NEVER `Set.from` there: Scala 3.9 std also keeps map key sets → `IntMap` /
    `LongMap` key set as `Set[Any]` → `contains("x")` = `ClassCastException`.
  - `NonEmptySet#toSet[B >: A]: Set[B]` = `inline`, `summonFrom` on `Set[A] =:= Set[B]` (same as `++`): exact → wrapped
    instance (sorted / custom-equality kept); wider → `setOf` (as `parse[B]`). NEVER widen via std `toSet[B]` /
    `Set.from` (map key set bug above).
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
- NEVER overload an extension on a lambda param's result type: each alternative has own receiver type param `A` → Scala
  can't pre-type lambda → resolves only via expected type → `val x = nev.flatMap(n => ...)` + 2-generator `for` w/o
  ascription = "Ambiguous overload" (PR #2 review). Members fine (`WithFilter`: `A` fixed by class). Same erasure →
  `@targetName`.
- `flatMap` = ONE extension `flatMap[Inner, Result](function: A => Inner)(using FlatMapResult[Inner, Result]): Result`.
  `NonEmptyVec.FlatMapResult[-Inner, Result]` (sealed, in companion, `@implicitNotFound` msg): `NonEmptyVec[B]` /
  `NonEmptySet[B]` → `NonEmptyVec[B]`, `IterableOnce[B]` / `Array[B]` → `Vector[B]`, `String` → `Vector[Char]`
  (Set: same kinds → `NonEmptySet[B]`, else `Set[B]` / `Set[Char]`). `Array` / `String` instances needed: std
  `flatMap(A => IterableOnce[B])` converts lambda result, type class sees it raw (PR #2 review). Wrap w/o copy
  (`ArraySeq.unsafeWrapArray`, `new WrappedString`), never rely on implicit conversion. Instances = private stateless
  objects, `asInstanceOf` per element type (as std `<:<.refl`) → no alloc per call (`Array[Any]` erases to `Object` →
  shared array instance takes `int[]`). Rejected: implicit value class holding overloads (`-source:future` rejects),
  match type result (illegal pattern inside companion; outside, opaque never provably disjoint → only first case
  reduces).
  - Widening by expected type (`val all: NonEmptySet[Any] = nes.flatMap(_ => words)`) = std parity. Covariant inners
    (`NonEmptyVec`, `IterableOnce`) widen via `-Inner`; invariant `NonEmptySet` inner → Set's `nonEmptySet` instance =
    `[B, C >: B]` (result elem `C`). Same `[B, C >: B]` on `NonEmptySet.WithFilter`'s set overload; nested `flatten`
    (all 4) = `flatten[C >: B]` (also restores std's explicit `flatten[B]`). Wildcard `NonEmptySet[? <: B]` impossible
    inside companion (opaque = type lambda → "unreducible application ... to wildcard arguments").
  - Explicit type args: std `flatMap[B]` (elem only) does NOT compile → give both (`flatMap[List[Int], Set[AnyVal]]`)
    or ascribe. Pinned in `TypeBoundariesSpec`. 1-arg overload `flatMap[B](A => IterableOnce[B])` beside type class
    probed → chosen for EVERY call w/o type args (more specific) → `nes.flatMap(n => NonEmptySet(n))` + 2-generator
    `for` fail. NEVER add it.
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
  results. Its `flatMap` takes non-empty inner of either kind too: std `WithFilter#flatMap` wants `IterableOnce` →
  guard + non-empty generator wouldn't compile (PR #2 review). Plus `Array[B]` / `String` overloads: overloaded member
  → no conversion of lambda result → array / string generator after guard wouldn't compile (PR #2 review). Same one
  allocation per guard as std.
- Specs assert result types on un-ascribed `val`s too (`val x = ...; val typed: T = x`): ascribed-only specs hid the
  `flatMap` ambiguity.
- Context params = `using` clauses (std: `implicit`). Explicit arg w/o `using` → std warns (3.9, err under app
  `-Werror`), ours fails: `nev.sorted(ord)` = index the sorted vector ("Required: Int"). README documents `using`
  spelling, specs cover it. NEVER `implicit` clauses to mimic std: `-source:future` rejects them.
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
