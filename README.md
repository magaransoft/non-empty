# non-empty

Non-empty collection types for Scala 3: `NonEmptyVec[A]` and `NonEmptySet[A]`. A value of either type holds at least
one element, and the compiler knows it: `head`, `max` and `reduce` need no `Option`, and every operation that keeps an
element keeps the type.

## Install

Published to GitHub Packages, which needs a token with `read:packages`:

```scala
resolvers += "GitHub Packages" at "https://maven.pkg.github.com/magaransoft/non-empty"
libraryDependencies += "com.magaran" %% "non-empty" % "0.1.0"
```

Scala 3.9.0 or later, JDK 21 or later. No dependencies beyond the Scala standard library.

## Usage

```scala
import com.magaran.nonempty.NonEmptySet
import com.magaran.nonempty.NonEmptyVec

val numbers: NonEmptyVec[Int] = NonEmptyVec(3, 1, 2)

numbers.head                           // 3
numbers.max                            // 3: no Option, there is always an element
numbers.map(_ * 2)                     // NonEmptyVec[Int]
numbers.sorted                         // NonEmptyVec[Int]
numbers.groupBy(_ % 2)                 // Map[Int, NonEmptyVec[Int]]: every group has an element
numbers.filter(_ > 5)                  // Vector[Int]: filtering may keep nothing
numbers.toSet                          // NonEmptySet[Int]
numbers.toList                         // ::[Int], the standard library's non-empty list

NonEmptyVec.parse(List(1, 2))          // Some of a NonEmptyVec holding 1 and 2
NonEmptyVec.parse(List.empty[Int])     // None
NonEmptyVec.unsafeFrom(checked)        // throws IllegalArgumentException when `checked` is empty
```

### Result types

Every public method of `Vector` (and of `Set`, for `NonEmptySet`) is available under the same name, with the most
precise result type the non-emptiness allows:

- An operation that keeps at least one element returns the non-empty type: `map`, `distinct`, `sortBy`, `appended`,
  `zipWithIndex`, `scanLeft`, `flatMap` to a `NonEmptyVec` or a `NonEmptySet` (either kind, on either type), and so
  on. `groupBy`, `grouped`, `sliding` and `permutations` give non-empty groups.
- An operation that can remove every element returns the plain collection: `filter`, `tail`, `drop`, `take`,
  `partition`, `flatMap` to collections that may be empty (arrays and strings included, as on the standard
  collections), and so on.
- `toVector` on a `NonEmptyVec` and `toSet` on a `NonEmptySet` give back the plain collection, the same instance.
  `toSet` widens too, as on a `Set`: `val anything: Set[Any] = roles.toSet` gives a new set where the old one could
  not answer for every element of the wider type, such as a sorted set or a map's key set. Converting to another
  collection gives its non-empty type where there is one: `NonEmptyVec#toSet` is a `NonEmptySet`,
  `NonEmptySet#toVector` a `NonEmptyVec`, and `toList` a `::`.

`flatMap` takes its result type from the function's, through `NonEmptyVec.FlatMapResult` (`NonEmptySet.FlatMapResult`),
so a `for` comprehension over non-empty generators of either kind stays non-empty, of the first generator's kind. A
guard can drop every element, so it gives the plain collection:

```scala
val roles: NonEmptySet[String] = NonEmptySet("admin", "editor")

numbers.flatMap(number => NonEmptySet(number, -number))     // NonEmptyVec[Int]
for (number <- numbers; role <- roles) yield (number, role) // NonEmptyVec[(Int, String)]
for (number <- numbers if number > 1; role <- roles) yield (number, role) // Vector[(Int, String)]
numbers.flatMap(number => number + 1)                       // does not compile: Int is not a collection
```

The result's element type widens when the expected type asks for it, as on the standard collections. `flatMap`'s two
type parameters are the function's result type and its own, so an explicit call names both; the standard
`flatMap[B]`, with the element type alone, does not compile:

```scala
val everything: NonEmptySet[Any] = numbers.toSet.flatMap(_ => roles) // NonEmptySet[Any]
numbers.flatMap[List[Int], Vector[AnyVal]](number => List(number))   // Vector[AnyVal]
numbers.flatMap[AnyVal](number => List(number))                      // does not compile: give both, or ascribe
```

An explicit `Ordering`, `Numeric` or other context argument is passed with `using`, as Scala 3 expects for the
standard collections too:

```scala
numbers.sorted(using Ordering.Int.reverse) // NonEmptyVec[Int]: 3, 2, 1
numbers.max(using Ordering.Int.reverse)    // 1
```

Without `using`, `Vector#sorted(ordering)` only warns, but `numbers.sorted(ordering)` does not compile: it reads as
indexing the sorted vector.

Methods whose answer is fixed on a non-empty collection are not offered, so calling one is a compile error:
`isEmpty`, `nonEmpty`, `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`,
`reduceOption`, `reduceLeftOption`, `reduceRightOption`. Use `head`, `max`, `reduce` and the rest instead.

### Not a Vector

Both types are opaque types over `Vector` and `Set`, with no wrapper object around the collection. They are not
subtypes of `Vector`, `Set`, `Seq` or `Iterable`, and there is no implicit conversion to them: pass `numbers.toVector`
to a method that takes a `Vector`, which costs nothing.

```scala
def describe(values: Vector[Int]): String = values.mkString(", ")

describe(numbers)          // does not compile
describe(numbers.toVector) // fine
```

Equality under `-language:strictEquality` works between two values of the same non-empty type.

## License

MIT
