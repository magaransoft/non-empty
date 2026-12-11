package com.magaran.nonempty

import scala.annotation.targetName
import scala.collection.immutable.HashSet
import scala.collection.mutable
import scala.collection.Factory
import scala.collection.IterableOps.SizeCompareOps
import scala.collection.LazyZip2
import scala.collection.Stepper
import scala.collection.StepperShape
import scala.collection.View
import scala.compiletime.error
import scala.reflect.ClassTag

import com.magaran.nonempty.NonEmptyIterableOnce.unwrapped

/** An immutable `Set` that holds at least one element.
  *
  * It behaves as a set built by `Set(...)`, because it always wraps one: a set of one to four elements, or a
  * `HashSet`. `parse` and `unsafeFrom` rebuild any other set they are given, a sorted set, a list set or a map's key
  * set included, so equality, hashing and membership use the elements' own `==` and `##`. The standard operations
  * on such a set give such a set, so every result keeps it.
  *
  * A final class around a `Set`, and an `IterableOnce` through its one parent, [[NonEmptyIterableOnce]]: it goes
  * wherever the standard library takes an `IterableOnce`. Its parent adds no method of its own, only compile-time
  * refusals of the deprecated ones every `IterableOnce` gets. It is not a `Set` or an `Iterable`, so a method that
  * takes one of those receives `.toSet`, which is the wrapped set itself. There is no implicit conversion. Invariant,
  * like `Set`. Those traits would bring the methods this type leaves out, and fix the result type of operators such
  * as `+` and `++`, which are final there, to a plain `Set`.
  *
  * Every public `Set` method is a member of the same name, with the most precise result type the non-emptiness allows.
  * One that provably keeps an element returns a `NonEmptySet` (`map`, `incl`, `union`, ...); one that can remove every
  * element returns a plain `Set` (`filter`, `excl`, `diff`, ...). `flatten` and `transpose` depend on the element type,
  * which a member cannot specialize on, so they are extension methods in the companion. Methods that only make sense
  * on a collection that may be empty are not offered: `isEmpty`, `nonEmpty`, `headOption`, `lastOption`, `maxOption`,
  * `minOption`, `maxByOption`, `minByOption`, `reduceOption`, `reduceLeftOption`, `reduceRightOption`. Deprecated `Set`
  * methods are not offered either.
  */
@SerialVersionUID(1L)
final class NonEmptySet[A] private (private[nonempty] val set: Set[A]) extends NonEmptyIterableOnce[A] {

  private[nonempty] def elements: Iterable[A] = set

  // Equality and rendering

  /** Equal to another non-empty set with the same elements, by their `==`, as `Set` equality is; equal sets have equal
    * hash codes. Never equal to a plain `Set`, which is not equal to a `NonEmptySet` either: compare through `toSet`.
    */
  infix override def equals(that: Any): Boolean = that match {
    case nonEmpty: NonEmptySet[?] => set.equals(nonEmpty.set)
    case _                        => false
  }

  override def hashCode(): Int = set.hashCode

  override def toString(): String = set.mkString("NonEmptySet(", ", ", ")")

  // Leaving the type

  /** The elements as a plain `Set`: the wrapped set itself, at a wider element type too, as `Set#toSet` gives. Sound
    * at any wider type, since the set tests membership with `==`.
    */
  def toSet[B >: A]: Set[B] = set.toSet[B]

  /** The elements as a non-empty vector, in iteration order. */
  def toVector: NonEmptyVec[A] = NonEmptyVec.assumeNonEmpty(set.toVector)

  /** The elements as a non-empty `List`, in iteration order: read from one iterator, since `tail` would rebuild the
    * rest as a new set, which keeps no order.
    */
  def toList: ::[A] = {
    val elements = set.iterator
    ::(elements.next(), elements.toList)
  }

  def toSeq: Seq[A]                                  = set.toSeq
  def toIndexedSeq: IndexedSeq[A]                    = set.toIndexedSeq
  def toArray[B >: A: ClassTag]: Array[B]            = set.toArray[B]
  def toBuffer[B >: A]: mutable.Buffer[B]            = set.toBuffer[B]
  def toMap[K, V](using ev: A <:< (K, V)): Map[K, V] = set.toMap
  infix def to[C](factory: Factory[A, C]): C         = set.to(factory)
  def iterator: Iterator[A]                          = set.iterator
  def view: View[A]                                  = set.view

  // `Set#lazyZip` types its source as the receiver's singleton, the wrapped set, which `lazyZip(...).map(...)`
  // rebuilds as a Set. Its type is that very Set, so widening it to one holds.
  infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Set[A]] =
    set.lazyZip(that).asInstanceOf[LazyZip2[A, B, Set[A]]]

  override def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S = set.stepper

  // Membership and size

  infix def apply(elem: A): Boolean                          = set(elem)
  infix def contains(elem: A): Boolean                       = set.contains(elem)
  infix def subsetOf(that: scala.collection.Set[A]): Boolean = set.subsetOf(that)
  def head: A                                                = set.head
  def last: A                                                = set.last
  def size: Int                                              = set.size
  override def knownSize: Int                                = set.knownSize
  infix def sizeCompare(otherSize: Int): Int                 = set.sizeCompare(otherSize)
  infix def sizeCompare(that: Iterable[?]): Int              = set.sizeCompare(that)
  def sizeIs: SizeCompareOps                                 = set.sizeIs

  // Adding: the set keeps at least the elements it had

  def + (elem: A): NonEmptySet[A]                                = new NonEmptySet(set + elem)
  infix def incl(elem: A): NonEmptySet[A]                        = new NonEmptySet(set.incl(elem))
  infix def union(that: scala.collection.Set[A]): NonEmptySet[A] = new NonEmptySet(set.union(that))
  def | (that: scala.collection.Set[A]): NonEmptySet[A]          = new NonEmptySet(set | that)

  /** The set with `that`'s elements added, by the set's own concatenation: it adds to the set rather than rebuilding
    * it, as `Set#++` does.
    */
  def ++ (that: IterableOnce[A]): NonEmptySet[A] = new NonEmptySet(set ++ unwrapped(that))

  /** The set with `suffix`'s elements added, at a wider element type: a new set built from both, as `Set#++` gives. */
  @targetName("concatWidened")
  def ++ [B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = new NonEmptySet(set ++ unwrapped(suffix))

  /** As `++`. */
  infix def concat(that: IterableOnce[A]): NonEmptySet[A] = new NonEmptySet(set.concat(unwrapped(that)))

  /** As `++`, at a wider element type. */
  @targetName("concatWidenedNamed")
  infix def concat[B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = new NonEmptySet(set.concat(unwrapped(suffix)))

  // Removing: may remove every element, so a plain Set

  def - (elem: A): Set[A]                                    = set - elem
  infix def excl(elem: A): Set[A]                            = set.excl(elem)
  def -- (that: IterableOnce[A]): Set[A]                     = set -- unwrapped(that)
  infix def removedAll(that: IterableOnce[A]): Set[A]        = set.removedAll(unwrapped(that))
  infix def diff(that: scala.collection.Set[A]): Set[A]      = set.diff(that)
  def &~ (that: scala.collection.Set[A]): Set[A]             = set &~ that
  infix def intersect(that: scala.collection.Set[A]): Set[A] = set.intersect(that)
  def & (that: scala.collection.Set[A]): Set[A]              = set & that

  // Transforming: one result per element keeps the set non-empty, though it may shrink

  infix def map[B](f: A => B): NonEmptySet[B] = new NonEmptySet(set.map(f))

  /** Each element to a collection, united: may be empty, so a plain `Set`. */
  infix def flatMap[B](f: A => IterableOnce[B]): Set[B] = set.flatMap(element => unwrapped(f(element)))

  /** Each element to a non-empty set or vector, united: never empty. Their element type may be narrower than the
    * result's, as `Set#flatMap` allows.
    */
  @targetName("flatMapNonEmptyIterableOnce")
  infix def flatMap[B](f: A => NonEmptyIterableOnce[B]): NonEmptySet[B] =
    new NonEmptySet(set.flatMap(element => f(element).elements))

  // `Set#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns,
  // branch by branch. An overloaded method converts no function result, so these two take them as `Set#flatMap`'s
  // conversion does, alone or on some branches beside collections on others. A string's elements are `Char`s, so the
  // overload that takes one has `Char` as the element type's lower bound; the other has none, so an array of `Int`s
  // stays a set of `Int`s: it is the more specific of the two, and is chosen when both apply.

  @targetName("flatMapArrayOrCollection")
  infix def flatMap[B](f: A => Array[? <: B] | IArray[B] | IterableOnce[B]): Set[B] =
    set.flatMap[B](element => NonEmptyVec.collectionOf(f(element)))

  @targetName("flatMapStringOrCollection")
  infix def flatMap[B >: Char](f: A => String | Array[? <: B] | IArray[B] | IterableOnce[B]): Set[B] =
    set.flatMap[B](element => NonEmptyVec.collectionOrString(f(element)))

  infix def collect[B](pf: PartialFunction[A, B]): Set[B] = set.collect(pf)
  infix def tapEach[U](f: A => U): NonEmptySet[A]         = new NonEmptySet(set.tapEach(f))
  def zipWithIndex: NonEmptySet[(A, Int)]                 = new NonEmptySet(set.zipWithIndex)

  /** Pairs up to the shorter side, a non-empty set or vector, which has an element too: never empty. */
  infix def zip[B](that: NonEmptyIterableOnce[B]): NonEmptySet[(A, B)] = new NonEmptySet(set.zip(that.elements))

  /** Pairs up to the shorter side, which may be empty. */
  infix def zip[B](that: IterableOnce[B]): Set[(A, B)] = set.zip(unwrapped(that))

  // `Set#zip` is not overloaded, so Scala types an argument such as `if (c) Array(n) else List(m)` against
  // `IterableOnce` and converts its array or string branch. This one is, so Scala types it on its own, as
  // `Array[Int] | List[Int]`: these two take such unions, a string's with `Char` as an element type's lower bound.

  @targetName("zipArrayOrCollection")
  infix def zip[B](that: Array[? <: B] | IArray[B] | IterableOnce[B]): Set[(A, B)] =
    set.zip(NonEmptyVec.collectionOf(that))

  @targetName("zipStringOrCollection")
  infix def zip[B >: Char](that: String | Array[? <: B] | IArray[B] | IterableOnce[B]): Set[(A, B)] =
    set.zip(NonEmptyVec.collectionOrString(that))

  infix def zipAll[A1 >: A, B](that: Iterable[B], thisElem: A1, thatElem: B): NonEmptySet[(A1, B)] =
    new NonEmptySet(set.zipAll(that, thisElem, thatElem))

  def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptySet[A1], NonEmptySet[A2]) = {
    val (lefts, rights) = set.unzip
    (new NonEmptySet(lefts), new NonEmptySet(rights))
  }

  def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptySet[A1], NonEmptySet[A2], NonEmptySet[A3]) = {
    val (firsts, seconds, thirds) = set.unzip3
    (new NonEmptySet(firsts), new NonEmptySet(seconds), new NonEmptySet(thirds))
  }

  infix def scan[B >: A](z: B)(op: (B, B) => B): NonEmptySet[B] =
    new NonEmptySet(set.scan(z)(op))

  infix def scanLeft[B](z: B)(op: (B, A) => B): NonEmptySet[B] =
    new NonEmptySet(set.scanLeft(z)(op))

  infix def scanRight[B](z: B)(op: (A, B) => B): NonEmptySet[B] =
    new NonEmptySet(set.scanRight(z)(op))

  // Grouping: every group and window holds an element

  infix def groupBy[K](f: A => K): Map[K, NonEmptySet[A]] =
    set.groupBy(f).transform((_, group) => new NonEmptySet(group))

  infix def groupMap[K, B](key: A => K)(f: A => B): Map[K, NonEmptySet[B]] =
    set.groupMap(key)(f).transform((_, group) => new NonEmptySet(group))

  infix def groupMapReduce[K, B](key: A => K)(f: A => B)(reduce: (B, B) => B): Map[K, B] =
    set.groupMapReduce(key)(f)(reduce)

  infix def grouped(size: Int): Iterator[NonEmptySet[A]]            = set.grouped(size).map(new NonEmptySet(_))
  infix def sliding(size: Int): Iterator[NonEmptySet[A]]            = set.sliding(size).map(new NonEmptySet(_))
  infix def sliding(size: Int, step: Int): Iterator[NonEmptySet[A]] = set.sliding(size, step).map(new NonEmptySet(_))

  /** The empty subset included. */
  def subsets(): Iterator[Set[A]] = set.subsets()

  /** `subsets(0)` yields the empty subset. */
  infix def subsets(len: Int): Iterator[Set[A]] = set.subsets(len)

  /** The last tail is empty. */
  def tails: Iterator[Set[A]] = set.tails

  /** The last init is empty. */
  def inits: Iterator[Set[A]] = set.inits

  // Selecting: may keep nothing, so a plain Set

  infix def withFilter(p: A => Boolean): NonEmptySet.WithFilter[A] = new NonEmptySet.WithFilter(set, p)

  infix def filter(pred: A => Boolean): Set[A]                               = set.filter(pred)
  infix def filterNot(pred: A => Boolean): Set[A]                            = set.filterNot(pred)
  infix def partition(p: A => Boolean): (Set[A], Set[A])                     = set.partition(p)
  infix def partitionMap[A1, A2](f: A => Either[A1, A2]): (Set[A1], Set[A2]) = set.partitionMap(f)
  infix def span(p: A => Boolean): (Set[A], Set[A])                          = set.span(p)
  infix def splitAt(n: Int): (Set[A], Set[A])                                = set.splitAt(n)
  infix def take(n: Int): Set[A]                                             = set.take(n)
  infix def takeRight(n: Int): Set[A]                                        = set.takeRight(n)
  infix def takeWhile(p: A => Boolean): Set[A]                               = set.takeWhile(p)
  infix def drop(n: Int): Set[A]                                             = set.drop(n)
  infix def dropRight(n: Int): Set[A]                                        = set.dropRight(n)
  infix def dropWhile(p: A => Boolean): Set[A]                               = set.dropWhile(p)
  infix def slice(from: Int, until: Int): Set[A]                             = set.slice(from, until)
  def tail: Set[A]                                                           = set.tail
  def init: Set[A]                                                           = set.init

  // Folding and reducing: an element is always there, so no Option

  infix def fold[A1 >: A](z: A1)(op: (A1, A1) => A1): A1   = set.fold(z)(op)
  infix def foldLeft[B](z: B)(op: (B, A) => B): B          = set.foldLeft(z)(op)
  infix def foldRight[B](z: B)(op: (A, B) => B): B         = set.foldRight(z)(op)
  infix def reduce[B >: A](op: (B, B) => B): B             = set.reduce(op)
  infix def reduceLeft[B >: A](op: (B, A) => B): B         = set.reduceLeft(op)
  infix def reduceRight[B >: A](op: (A, B) => B): B        = set.reduceRight(op)
  def max[B >: A](using ord: Ordering[B]): A               = set.max[B]
  def min[B >: A](using ord: Ordering[B]): A               = set.min[B]
  infix def maxBy[B](f: A => B)(using ord: Ordering[B]): A = set.maxBy(f)
  infix def minBy[B](f: A => B)(using ord: Ordering[B]): A = set.minBy(f)
  def sum[B >: A](using num: Numeric[B]): B                = set.sum[B]
  def product[B >: A](using num: Numeric[B]): B            = set.product[B]

  // Querying

  infix def count(p: A => Boolean): Int                           = set.count(p)
  infix def exists(p: A => Boolean): Boolean                      = set.exists(p)
  infix def forall(p: A => Boolean): Boolean                      = set.forall(p)
  infix def find(p: A => Boolean): Option[A]                      = set.find(p)
  infix def collectFirst[B](pf: PartialFunction[A, B]): Option[B] = set.collectFirst(pf)
  infix def foreach[U](f: A => U): Unit                           = set.foreach(f)

  infix def corresponds[B](that: IterableOnce[B])(p: (A, B) => Boolean): Boolean =
    set.corresponds(unwrapped(that))(p)

  // Rendering and copying

  def mkString: String                                                = set.mkString
  infix def mkString(sep: String): String                             = set.mkString(sep)
  infix def mkString(start: String, sep: String, end: String): String = set.mkString(start, sep, end)
  infix def addString(b: mutable.StringBuilder): b.type               = set.addString(b)

  infix def addString(b: mutable.StringBuilder, sep: String): b.type =
    set.addString(b, sep)

  infix def addString(b: mutable.StringBuilder, start: String, sep: String, end: String): b.type =
    set.addString(b, start, sep, end)

  infix def copyToArray[B >: A](dest: Array[B]): Int             = set.copyToArray(dest)
  infix def copyToArray[B >: A](dest: Array[B], start: Int): Int = set.copyToArray(dest, start)

  infix def copyToArray[B >: A](dest: Array[B], start: Int, n: Int): Int =
    set.copyToArray(dest, start, n)

  // The set as a predicate on elements

  infix def andThen[C](g: Boolean => C): A => C = set.andThen(g)
  infix def compose[S](g: S => A): S => Boolean = set.compose(g)

  // Refused, as `NonEmptyIterableOnce` refuses the rest: `Set` has no `sameElements` member, only the deprecated
  // extension every `IterableOnce` gets, which this member comes before.

  infix inline def sameElements[B >: A](that: IterableOnce[B]): Nothing =
    error("sameElements is deprecated on a Set in the standard library: compare with ==, or through toSet")
}

object NonEmptySet {

  /** The set of `element` and `elements`. */
  def apply[A](element: A, elements: A*): NonEmptySet[A] =
    new NonEmptySet(Set.newBuilder[A].addOne(element).addAll(elements).result())

  /** `elements` as a non-empty set, or `None` when there are none. A set `Set(...)` would build, of one to four
    * elements or a `HashSet`, is kept as it is; any other collection is rebuilt into one, a sorted set, a list set or a
    * map's key set included, so it tests membership with `==` as a `Set(...)` does.
    */
  def parse[A](elements: IterableOnce[A]): Option[NonEmptySet[A]] = {
    val set = setOf(elements)
    if (set.isEmpty) None else Some(new NonEmptySet(set))
  }

  /** `elements` as a non-empty set, for a caller that has already established there is at least one. Kept or rebuilt
    * as by `parse`.
    *
    * @throws IllegalArgumentException
    *   when there are no elements
    */
  def unsafeFrom[A](elements: IterableOnce[A]): NonEmptySet[A] = {
    val set = setOf(elements)
    if (set.isEmpty) throw new IllegalArgumentException("NonEmptySet.unsafeFrom: no elements, at least one required")
    else new NonEmptySet(set)
  }

  /** `elements` as the kind of set `Set(...)` builds, the only kind a `NonEmptySet` wraps. A set of one to four
    * elements or a `HashSet` is one already, and is kept, at `A` too when `A` is wider than the type it was built at:
    * it tests membership with `==`, which answers at any type. Anything else is rebuilt from its iterator. Not
    * `Set.from`: it also keeps a list set, which `Set(...)` never builds, and a map's key set, which tests membership
    * with the map's own lookup; an `IntMap`'s throws `ClassCastException` on a key that is not an `Int`. A
    * `NonEmptySet` or `NonEmptyVec` is read as the collection it wraps, so a non-empty set's own set is kept.
    */
  private def setOf[A](elements: IterableOnce[A]): Set[A] = unwrapped(elements) match {
    // The element type cannot be tested at runtime, and need not be: equality answers at any type.
    case kept: (HashSet[?] | Set.Set1[?] | Set.Set2[?] | Set.Set3[?] | Set.Set4[?]) => kept.asInstanceOf[Set[A]]
    case other                                                                      => Set.from(other.iterator)
  }

  /** `set` as a non-empty set, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](set: Set[A]): NonEmptySet[A] = new NonEmptySet(set)

  given nonEmptySetCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptySet[A], NonEmptySet[B]] = CanEqual.derived

  // `flatten` and `transpose` depend on the element type, which a member cannot specialize on: overloads that differ
  // only in a context parameter are ambiguous. So they are extensions on the receivers they serve, found here, in the
  // companion. The class declares no member of either name, which would hide them.

  // A set of non-empty collections keeps both levels non-empty. The inner collections may be sets, vectors or both, of
  // different element types. The outer wildcard is for the set's own invariance: a set of a `NonEmptySet[Pen]` and a
  // `NonEmptySet[Sheet]` holds rows of a bounded wildcard type, each a `NonEmptyIterableOnce` of their supertype, as
  // `Set#flatten` reads any row as an `IterableOnce[B]`. No row conversion: this extension is chosen by the receiver,
  // before an explicit `using` argument is read, and a conversion may empty a row. The standard `flatten(using f)` is
  // `flatMap(f)`, which takes one.
  extension [B](nested: NonEmptySet[? <: NonEmptyIterableOnce[B]]) {

    /** Every inner collection's elements, united: never empty, since each inner collection has one. Takes the element
      * type, as `Set#flatten` does, which invariant inner sets would not otherwise let widen.
      */
    def flatten[C >: B]: NonEmptySet[C] = new NonEmptySet(nested.set.flatMap[C](_.elements))

    /** Rows to columns, in iteration order, as non-empty sets whatever the rows' kind, as `Set#transpose` gives sets.
      * Every row must have the same size, as `Set#transpose` requires. Takes the element type, as `Set#transpose`
      * does. Reads each row in place, with no intermediate set of rows to hash.
      */
    def transpose[C >: B]: NonEmptySet[NonEmptySet[C]] =
      new NonEmptySet(nested.set.transpose[C](using _.elements).map(new NonEmptySet(_)))
  }

  extension [A](elements: NonEmptySet[A]) {

    /** Every inner collection's elements, united: may be empty, so a plain `Set`. */
    def flatten[B](using asIterable: A => IterableOnce[B]): Set[B] =
      elements.set.flatMap(element => unwrapped(asIterable(element)))

    /** Rows to columns, in iteration order. Zero-width rows give no column, so the outer Set may be empty; every
      * column holds an element of each row, and there is a row, so each column is non-empty.
      */
    def transpose[B](using asIterable: A => Iterable[B]): Set[NonEmptySet[B]] =
      elements.set.transpose.map(new NonEmptySet(_))
  }

  /** What a guard in a `for` comprehension yields: a standard `WithFilter` over `Set`, so it goes where the standard
    * view goes and serializes as it does, with `flatMap` also taking a function to a non-empty set or vector, as
    * `NonEmptySet#flatMap` does, so a non-empty generator can follow the guard. A guard can drop every element, so
    * every result is a plain `Set`. An array or string generator, or one that is an array on some branches, works as
    * on a `Set`: overloads of their own, since an overloaded method applies no conversion to the function's result.
    */
  @SerialVersionUID(1L)
  final class WithFilter[A] private[NonEmptySet] (set: Set[A], predicate: A => Boolean)
      extends scala.collection.WithFilter[A, Set] {

    infix def map[B](f: A => B): Set[B] = set.withFilter(predicate).map(f)

    // The standard view's own `flatMap`, so the only overload that keeps the JVM name.
    infix def flatMap[B](f: A => IterableOnce[B]): Set[B] =
      set.withFilter(predicate).flatMap(element => unwrapped(f(element)))

    @targetName("flatMapNonEmptyIterableOnce")
    infix def flatMap[B](f: A => NonEmptyIterableOnce[B]): Set[B] =
      set.withFilter(predicate).flatMap(element => f(element).elements)

    @targetName("flatMapArrayOrCollection")
    infix def flatMap[B](f: A => Array[? <: B] | IArray[B] | IterableOnce[B]): Set[B] =
      set.withFilter(predicate).flatMap[B](element => NonEmptyVec.collectionOf(f(element)))

    @targetName("flatMapStringOrCollection")
    infix def flatMap[B >: Char](f: A => String | Array[? <: B] | IArray[B] | IterableOnce[B]): Set[B] =
      set.withFilter(predicate).flatMap[B](element => NonEmptyVec.collectionOrString(f(element)))

    infix def foreach[U](f: A => U): Unit = set.withFilter(predicate).foreach(f)

    infix def withFilter(q: A => Boolean): WithFilter[A] =
      new WithFilter(set, element => predicate(element) && q(element))
  }
}
