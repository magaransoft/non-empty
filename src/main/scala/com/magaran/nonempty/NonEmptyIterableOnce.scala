package com.magaran.nonempty

import scala.collection.mutable
import scala.compiletime.error

/** Either non-empty collection: a `NonEmptyVec` or a `NonEmptySet`.
  *
  * An `IterableOnce`, so both go wherever the standard library takes one: `Vector#flatMap`'s function may return one,
  * `List(vector).flatten` reads them, `Vector.from` and `++` take them. It also lets one signature of this library
  * take either type, of any element subtype, where a non-empty argument gives a non-empty result: the result of
  * `flatMap`'s function, the argument of `zip`, the inner collections of `flatten` and `transpose`. Covariant, as
  * `IterableOnce` is, above the invariant `Set`.
  *
  * `IterableOnce` brings no method beyond `iterator`, `knownSize` and `stepper`, which both types define. Its companion
  * does: deprecated extension methods for any `IterableOnce`, among them the methods these types leave out, which make
  * no sense on a collection that always has an element. Each of those that these types do not define is refused here
  * at compile time, with what to use instead, so it cannot be reached on either type. Code that takes a plain
  * `IterableOnce` is not affected: there they are the standard deprecated methods, and answer as they do for any
  * collection.
  *
  * An abstract class with a package-private constructor rather than a trait, so only this library's two types extend
  * it: a trait cannot be closed to them, since `sealed` would put both in this file, and code outside the package
  * could implement its package-private member, with elements that may be empty.
  */
abstract class NonEmptyIterableOnce[+A] private[nonempty] () extends IterableOnce[A] with Serializable {

  /** The wrapped standard collection, to read the elements from. */
  private[nonempty] def elements: Iterable[A]

  // Refused: a member, even an `inline` one that only reports an error, comes before the companion's extension
  // methods, so a call on either type stops here. These are never compiled into a call: there is nothing to run.

  inline def isEmpty: Nothing = error("isEmpty is always false: a non-empty collection has an element")

  inline def nonEmpty: Nothing = error("nonEmpty is always true: a non-empty collection has an element")

  infix inline def reduceOption[B >: A](operation: (B, B) => B): Nothing =
    error("reduceOption is always Some on a non-empty collection: use reduce")

  infix inline def reduceLeftOption[B >: A](operation: (B, A) => B): Nothing =
    error("reduceLeftOption is always Some on a non-empty collection: use reduceLeft")

  infix inline def reduceRightOption[B >: A](operation: (A, B) => B): Nothing =
    error("reduceRightOption is always Some on a non-empty collection: use reduceRight")

  inline def toIterator: Nothing = error("toIterator is deprecated in the standard library: use iterator")

  inline def toStream: Nothing = error("toStream is deprecated in the standard library: use to(LazyList)")

  inline def toIterable: Nothing = error("toIterable is deprecated in the standard library: use to(Iterable)")

  inline def toTraversable: Nothing = error("toTraversable is deprecated in the standard library: use to(Iterable)")

  infix inline def copyToBuffer[B >: A](destination: mutable.Buffer[B]): Nothing =
    error("copyToBuffer is deprecated in the standard library: use destination ++= elements")

  inline def /: [B](initial: B)(operation: (B, A) => B): Nothing =
    error("/: is deprecated in the standard library: use foldLeft")

  inline def :\ [B](initial: B)(operation: (A, B) => B): Nothing =
    error(""":\ is deprecated in the standard library: use foldRight""")
}
