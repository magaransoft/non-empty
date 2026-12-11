package com.magaran.nonempty

/** Either non-empty collection: a `NonEmptyVec` or a `NonEmptySet`.
  *
  * A marker with no public member. It lets one signature take either type, of any element subtype, where the
  * standard collections take any collection: the result of `flatMap`'s function, the argument of `zip`, the inner
  * collections of `flatten` and `transpose`. Covariant, as `Iterable` is above the invariant `Set`. It brings no
  * method of its own, so the two types still offer only their own members.
  *
  * An abstract class with a package-private constructor rather than a trait, so only this library's two types extend
  * it: a trait cannot be closed to them, since `sealed` would put both in this file, and code outside the package
  * could implement its package-private member, with elements that may be empty.
  */
abstract class NonEmptyCollection[+A] private[nonempty] () extends Serializable {

  /** The wrapped standard collection, to read the elements from. */
  private[nonempty] def elements: Iterable[A]
}
