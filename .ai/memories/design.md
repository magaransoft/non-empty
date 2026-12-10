# Design

Current rules, `NonEmptyVec` / `NonEmptySet`. Owner + Emil, 2026-12-10. Story + rejected options →
[design-history.md](design-history.md).

## Types

- `opaque type NonEmptyVec[+A] = Vector[A]`, `opaque type NonEmptySet[A] = Set[A]` (invariant, like `Set`).
- NO upper bound → not `Vector` / `Set` / `Iterable` subtype. No wrapper class → no boxing.
- 0.1 ships these two only. New type only when real use needs one. `NonEmptyList` never → std `::[A]` covers.

## API

- Every public `Vector` / `Set` method → extension, same name, best result type:
  - provably non-empty result → non-empty type (`map`, `distinct`, `sortBy`, `appended`, `zipWithIndex`, ...).
  - may-empty result → plain type (`filter`, `tail`, `init`, `drop`, `take`, `diff`, ...).
- Removed (meaningless on non-empty) → plain omission → "not a member" compile err: `isEmpty`, `nonEmpty`,
  `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`, `reduceOption`,
  `reduceLeftOption`, `reduceRightOption`.
- Deprecated `Vector` / `Set` methods → not forwarded.
- `toX`: X = own plain counterpart → std type (`NonEmptyVec#toVector: Vector`, `NonEmptySet#toSet: Set`). Else → best
  type (`NonEmptyVec#toSet: NonEmptySet`, `NonEmptySet#toVector: NonEmptyVec`, `toList: ::[A]` on both).
- NO implicit `Conversion` to `Vector` / `Set`, no `into` → consumer calls `.toVector` / `.toSet`.
- Construction: `apply(element, elements*)`; `parse(IterableOnce[A]): Option[...]` (input already `Vector` / `Set` →
  reused, no copy); public `unsafeFrom` → `IllegalArgumentException` on empty.
- `CanEqual` given in companion (strict equality; not `Seq` subtype → no std one applies).

## Boundaries

- Zero deps beyond Scala std lib. JSON codecs, schema, DB `TypeMapper` → Sky / SEA modules, never here.
- Sky: recognize types natively (schema `minItems`, size constraint annotations, nested elements). SEA: `in` /
  `notIn` overloads w/o empty-collection policy. Both = work in those repos.

## Layout (probe-verified: Scala 3.9.0, app compiler options)

- Extensions directly in companion object. Top-level opaque type transparent inside companion → `nonEmpty.head` there
  = `Vector` member, no recursion.
- Overloads differing only in fn result type (`flatMap(A => NonEmptyVec[B])` vs `flatMap(A => IterableOnce[B])`)
  resolve right at call site. Same erasure → `@targetName` on one.
- `for ... yield` keeps non-empty type (extension `map` / `flatMap`).
- Never add `Conversion` back: ambiguity vs extensions (`head`, `filter`, `toVector`) + removed methods reachable
  again through it.

## Completeness test

Reflect `Vector` / `Set` public methods vs extensions. Each = forwarded or in explicit exclusion list (removed /
deprecated, reason per entry). New std method → test fails until forwarded or excluded.
