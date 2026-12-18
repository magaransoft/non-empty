# Changelog

All notable changes to **non-empty** are documented here, one entry per published version, newest first. The format
is derived from [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

Pre-1.0 semantic-versioning caveat: breaking changes may land in any `0.x` version and are called out in a leading
**Breaking** section of the affected entry. From 1.0.0 on, that section retires — major versions alone carry the
breaking signal.

## [Unreleased]

## [0.1.1] — 2026-12-18

Published on Maven Central (#5); the code is 0.1.0's. 0.1.0 stays on GitHub Packages only.

### Changed

- **Maven Central**: `"com.magaran" %% "non-empty" % "0.1.1"` resolves with no extra resolver and no token. The
  artifacts are signed.

## [0.1.0] — 2026-12-15

First release: non-empty collection types for Scala 3, around a `Vector` and a `Set` (#1). Scala 3.9.0 or later,
JDK 21 or later, no dependencies beyond the Scala standard library.

### Added

- **`NonEmptyVec[+A]` and `NonEmptySet[A]`**, final classes around a `Vector` and a `Set` that hold at least one
  element. Every operation of `Vector` (of `Set`, for `NonEmptySet`) keeps its standard name, with the most precise
  result type non-emptiness allows: an operation that keeps an element keeps the non-empty type (`map`, `sorted`,
  `distinct`, the groups of `groupBy`), one that may remove every element gives the plain collection (`filter`,
  `tail`, `drop`). `head`, `max` and `reduce` need no `Option`. `flatten` and `transpose` are extension methods in the
  companions; `empty` and the collection plumbing (`iterableFactory`, `canEqual`, `isTraversableAgain`, and
  `className` on a `NonEmptyVec`) are left out.
- **Construction**: `apply(element, elements*)`, `parse` (an `Option`, `None` for an empty input) and `unsafeFrom`
  (throws `IllegalArgumentException` for an empty input). A `NonEmptySet` behaves as a set built by `Set(...)`,
  whatever it was parsed from.
- **`flatMap` takes its result type from the function's**: a function to a non-empty collection, of either kind,
  keeps the non-empty type, so a `for` comprehension over non-empty generators stays non-empty; a guard gives the
  plain collection. `flatten` and `transpose` of rows of non-empty collections give non-empty results.
- **Conversions**: `toVector` on a `NonEmptyVec` and `toSet` on a `NonEmptySet` hand over the wrapped collection;
  `NonEmptyVec#toSet` is a `NonEmptySet`, `NonEmptySet#toVector` a `NonEmptyVec`, and `toList` a `::`.
- **`NonEmptyIterableOnce[+A]`**, the common parent, is an `IterableOnce`: both types go wherever the standard library
  takes one. They are not subtypes of `Vector`, `Set`, `Seq` or `Iterable`, and there is no implicit conversion to
  them.
- **Compile-time refusals**: the methods whose answer is fixed on a non-empty collection (`isEmpty`, `nonEmpty`,
  `headOption`, `maxOption`, `reduceOption` and the rest) are not offered, and the standard library's deprecated
  `IterableOnce` extensions report what to use instead.
- Under `-language:strictEquality`, two `NonEmptyVec`s, or two `NonEmptySet`s, compare when their element types do:
  a `CanEqual` for the element type must be available. Both types are serializable.

[Unreleased]: https://github.com/magaransoft/non-empty/compare/v0.1.1..HEAD
[0.1.1]: https://github.com/magaransoft/non-empty/compare/v0.1.0..v0.1.1
[0.1.0]: https://github.com/magaransoft/non-empty/tree/v0.1.0
