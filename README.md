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

Every operation of `Vector` (and of `Set`, for `NonEmptySet`) is available under the same name, with the most
precise result type the non-emptiness allows, except the few left out below:

- An operation that keeps at least one element returns the non-empty type: `map`, `distinct`, `sortBy`, `appended`,
  `zipWithIndex`, `scanLeft`, `flatMap` to a `NonEmptyVec` or a `NonEmptySet` (either kind, on either type), and so
  on. `groupBy`, `grouped`, `sliding` and `permutations` give non-empty groups.
- An operation that can remove every element returns the plain collection: `filter`, `tail`, `drop`, `take`,
  `partition`, `flatMap` to collections that may be empty (arrays and strings included, as on the standard
  collections), and so on.
- `toVector` on a `NonEmptyVec` and `toSet` on a `NonEmptySet` give back the plain collection, the same instance.
  `toSet` widens too, as on a `Set`: `val anything: Set[Any] = roles.toSet`. Converting to another collection gives
  its non-empty type where there is one: `NonEmptyVec#toSet` is a `NonEmptySet`, `NonEmptySet#toVector` a
  `NonEmptyVec`, and `toList` a `::`.
- `flatten` and `transpose` of a collection of non-empty collections give non-empty results, rows of either kind or
  both. They are extension methods in the companions rather than members, and take no row conversion: the standard
  `flatten(using f)` is `flatMap(f)`, which works here too with the plain result a conversion that may empty a row
  needs. For `transpose(using f)`, convert the outer collection to its plain type first:
  `rows.toVector.transpose(using f)` on a `NonEmptyVec`, `rows.toSet.transpose(using f)` on a `NonEmptySet`.

`flatMap` takes its result type from the function's: its overloads give the non-empty type for a function to a
non-empty collection, of either kind, and the plain one otherwise. So a `for` comprehension over non-empty generators
stays non-empty, of the first generator's kind. A guard can drop every element, so it gives the plain collection:

```scala
val roles: NonEmptySet[String] = NonEmptySet("admin", "editor")

numbers.flatMap(number => NonEmptySet(number, -number))     // NonEmptyVec[Int]
for (number <- numbers; role <- roles) yield (number, role) // NonEmptyVec[(Int, String)]
for (number <- numbers if number > 1; role <- roles) yield (number, role) // Vector[(Int, String)]
numbers.flatMap(number => number + 1)                       // does not compile: Int is not a collection
```

The result's element type widens as on the standard collections, through the expected type or an explicit type
argument:

```scala
val everything: NonEmptySet[Any] = numbers.toSet.flatMap(_ => roles) // NonEmptySet[Any]
numbers.flatMap[AnyVal](number => List(number))                      // Vector[AnyVal]
val letters: Set[AnyVal] = roles.flatMap(role => role)               // Set[AnyVal]
```

A function may return an array, an immutable array (`IArray`) or a string on some branches and another collection on
others, as with the standard `flatMap`: `numbers.flatMap(number => if (number > 1) Array(number) else Nil)` is a
`Vector[Int]`, and `roles.flatMap(role => if (role.isEmpty) List('?') else role)` a `Set[Char]`. So may the argument
of `zip` and the replacement of `NonEmptyVec#patch`: `numbers.zip(if (known) Array(1) else Nil)` is a
`Vector[(Int, Int)]`.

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
`reduceOption`, `reduceLeftOption`, `reduceRightOption`. Use `head`, `max`, `reduce` and the rest instead. Nor are
`empty`, which builds an empty collection of the same kind, and the collection plumbing `iterableFactory`, `canEqual`
and `isTraversableAgain`. Neither are the standard library's deprecated methods: those an `IterableOnce` would get,
such as `toIterator`, `toStream` or `/:`, report what to use instead.

### Not a Vector, but an IterableOnce

Both types are final classes around a `Vector` and a `Set`, and an `IterableOnce`: they go wherever the standard
library takes one.

```scala
Vector(0).flatMap(_ => numbers)     // Vector[Int]
List(numbers, numbers).flatten      // List[Int]
Vector(0) ++ numbers                // Vector[Int]
numbers ++ NonEmptyVec(4, 5)        // NonEmptyVec[Int]
```

The standard library shares structure only with its own types. This library's methods hand over the wrapped vector or
set when given one of these types, so `numbers ++ others` shares `others`' nodes, as `Vector ++ Vector` does. A
standard method doesn't know these types: `Vector(0) ++ numbers` copies every element, and
`Vector(0) ++ numbers.toVector` shares them.

They are not subtypes of `Vector`, `Set`, `Seq` or `Iterable`, and there is no implicit conversion to them: pass
`numbers.toVector` to a method that takes a `Vector`, which hands over the wrapped vector itself, no copy. Those
traits would bring back the methods these types leave out, and their final operators, such as `:+` and `++`, would
return the plain collection.

```scala
def describe(values: Vector[Int]): String = values.mkString(", ")

describe(numbers)          // does not compile
describe(numbers.toVector) // fine
```

Their common parent is `NonEmptyIterableOnce[A]`, which adds nothing to `IterableOnce` but refusals. It names
"either non-empty collection" where a non-empty argument gives a non-empty result: the result of `flatMap`'s
function, the argument of `zip`, and the rows that `flatten` and `transpose` read, which may be vectors, sets or both.
Only these two types extend it. The `IterableOnce` companion offers every `IterableOnce` deprecated extension methods,
`isEmpty` among them: `NonEmptyIterableOnce` refuses each of those these types do not define, at compile time. Code
that takes a plain `IterableOnce` still gets them, and they answer as for any collection.

A `NonEmptySet` behaves as a set built by `Set(...)`, whatever it was built from: `parse` and `unsafeFrom` rebuild a
sorted set, a list set or a map's key set into one. Its equality, hashing and membership use the elements' own `==`
and `##`: one parsed from a case-insensitive sorted set that holds `"a"` does not contain `"A"`.

Under `-language:strictEquality`, two `NonEmptyVec`s, or two `NonEmptySet`s, compare when their element types do:
`NonEmptyVec(Item(1)) == NonEmptyVec(Item(1))` needs `Item` to derive `CanEqual`, as
`Vector(Item(1)) == Vector(Item(1))` does.

## License

MIT
