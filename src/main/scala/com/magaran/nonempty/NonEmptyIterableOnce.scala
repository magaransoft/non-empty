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
  //
  // One message serves a `NonEmptyVec`, a `NonEmptySet` and a value typed as this class. The replacement a message
  // names is a member of the two types; on this class it is not, and the same name reaches a deprecated extension
  // again, so the message also names the form through `iterator`, which works on all three.

  inline def isEmpty: Nothing = error("isEmpty is always false: a non-empty collection has an element")

  inline def nonEmpty: Nothing = error("nonEmpty is always true: a non-empty collection has an element")

  infix inline def reduceOption[B >: A](f: (B, B) => B): Nothing =
    error(
      "reduceOption is always Some on a non-empty collection: " +
        "use reduce, or iterator.reduce on a NonEmptyIterableOnce"
    )

  infix inline def reduceLeftOption[B >: A](f: (B, A) => B): Nothing =
    error(
      "reduceLeftOption is always Some on a non-empty collection: " +
        "use reduceLeft, or iterator.reduceLeft on a NonEmptyIterableOnce"
    )

  infix inline def reduceRightOption[B >: A](f: (A, B) => B): Nothing =
    error(
      "reduceRightOption is always Some on a non-empty collection: " +
        "use reduceRight, or iterator.reduceRight on a NonEmptyIterableOnce"
    )

  inline def toIterator: Nothing = error("toIterator is deprecated in the standard library: use iterator")

  inline def toStream: Nothing =
    error(
      "toStream is deprecated in the standard library: " +
        "use to(LazyList), or iterator.to(LazyList) on a NonEmptyIterableOnce"
    )

  inline def toIterable: Nothing =
    error(
      "toIterable is deprecated in the standard library: " +
        "use to(Iterable), or iterator.to(Iterable) on a NonEmptyIterableOnce"
    )

  inline def toTraversable: Nothing =
    error(
      "toTraversable is deprecated in the standard library: " +
        "use to(Iterable), or iterator.to(Iterable) on a NonEmptyIterableOnce"
    )

  infix inline def copyToBuffer[B >: A](dest: mutable.Buffer[B]): Nothing =
    error("copyToBuffer is deprecated in the standard library: use destination ++= elements")

  inline def /: [B](z: B)(op: (B, A) => B): Nothing =
    error("/: is deprecated in the standard library: use foldLeft, or iterator.foldLeft on a NonEmptyIterableOnce")

  inline def :\ [B](z: B)(op: (A, B) => B): Nothing =
    error(":\\ is deprecated in the standard library: use foldRight, or iterator.foldRight on a NonEmptyIterableOnce")
}

object NonEmptyIterableOnce {

  /** `elements` as a standard method recognizes it: the wrapped vector or set when it is one of this library's types,
    * as it is otherwise. The standard library shares structure only with its own types: `HashSet#concat` reuses
    * another `HashSet`'s hash trie, `Vector`'s concatenation another `Vector`'s nodes. Given the wrapper itself, they
    * rehash or copy every element.
    */
  private[nonempty] def unwrapped[A](elements: IterableOnce[A]): IterableOnce[A] = elements match {
    case nonEmpty: NonEmptyIterableOnce[A] => nonEmpty.elements
    case other                             => other
  }
}
