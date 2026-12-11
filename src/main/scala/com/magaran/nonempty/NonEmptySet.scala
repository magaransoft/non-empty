package com.magaran.nonempty

import scala.annotation.targetName
import scala.collection.immutable.HashSet
import scala.collection.immutable.WrappedString
import scala.collection.mutable
import scala.collection.Factory
import scala.collection.IterableOps.SizeCompareOps
import scala.collection.LazyZip2
import scala.collection.Stepper
import scala.collection.StepperShape
import scala.collection.View
import scala.reflect.ClassTag

/** An immutable `Set` that holds at least one element.
  *
  * It behaves as a set built by `Set(...)`, because it always wraps one: a set of one to four elements, or a
  * `HashSet`. `parse` and `unsafeFrom` rebuild any other set they are given, a sorted set, a list set or a map's key
  * set included, so equality, hashing and membership use the elements' own `==` and `##`. The standard operations
  * on such a set give such a set, so every result keeps it.
  *
  * A final class around a `Set`, extending no collection trait: it is not a `Set` or an `Iterable`, so a method that
  * takes one of those receives `.toSet`, which is the wrapped set itself. There is no implicit conversion. Invariant,
  * like `Set`. The standard traits would bring the methods this type leaves out, and fix the result type of operators
  * such as `+` and `++`, which are final there, to a plain `Set`.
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
final class NonEmptySet[A] private (private[nonempty] val set: Set[A]) extends Serializable {

  // Equality and rendering

  /** Equal to another non-empty set with the same elements, by their `==`, as `Set` equality is; equal sets have equal
    * hash codes. Never equal to a plain `Set`, which is not equal to a `NonEmptySet` either: compare through `toSet`.
    */
  infix override def equals(other: Any): Boolean = other match {
    case that: NonEmptySet[?] => set.equals(that.set)
    case _                    => false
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

  def toSeq: Seq[A]                                      = set.toSeq
  def toIndexedSeq: IndexedSeq[A]                        = set.toIndexedSeq
  def toArray[B >: A: ClassTag]: Array[B]                = set.toArray[B]
  def toBuffer[B >: A]: mutable.Buffer[B]                = set.toBuffer[B]
  def toMap[K, V](using asPair: A <:< (K, V)): Map[K, V] = set.toMap
  infix def to[C](factory: Factory[A, C]): C             = set.to(factory)
  def iterator: Iterator[A]                              = set.iterator
  def view: View[A]                                      = set.view

  // `Set#lazyZip` types its source as the receiver's singleton, the wrapped set, which `lazyZip(...).map(...)`
  // rebuilds as a Set. Its type is that very Set, so widening it to one holds.
  infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Set[A]] =
    set.lazyZip(that).asInstanceOf[LazyZip2[A, B, Set[A]]]

  def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S = set.stepper

  // Membership and size

  infix def apply(element: A): Boolean                       = set(element)
  infix def contains(element: A): Boolean                    = set.contains(element)
  infix def subsetOf(that: scala.collection.Set[A]): Boolean = set.subsetOf(that)
  def head: A                                                = set.head
  def last: A                                                = set.last
  def size: Int                                              = set.size
  def knownSize: Int                                         = set.knownSize
  infix def sizeCompare(otherSize: Int): Int                 = set.sizeCompare(otherSize)
  infix def sizeCompare(that: Iterable[?]): Int              = set.sizeCompare(that)
  def sizeIs: SizeCompareOps                                 = set.sizeIs

  // Adding: the set keeps at least the elements it had

  def + (element: A): NonEmptySet[A]                             = new NonEmptySet(set + element)
  infix def incl(element: A): NonEmptySet[A]                     = new NonEmptySet(set.incl(element))
  infix def union(that: scala.collection.Set[A]): NonEmptySet[A] = new NonEmptySet(set.union(that))
  def | (that: scala.collection.Set[A]): NonEmptySet[A]          = new NonEmptySet(set | that)

  /** The set with `suffix`'s elements added, by the set's own concatenation: it adds to the set rather than rebuilding
    * it, as `Set#++` does.
    */
  def ++ (suffix: IterableOnce[A]): NonEmptySet[A] = new NonEmptySet(set ++ suffix)

  /** The set with `suffix`'s elements added, at a wider element type: a new set built from both, as `Set#++` gives. */
  @targetName("concatWidened")
  def ++ [B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = new NonEmptySet(set ++ suffix)

  /** As `++`. */
  infix def concat(suffix: IterableOnce[A]): NonEmptySet[A] = new NonEmptySet(set.concat(suffix))

  /** As `++`, at a wider element type. */
  @targetName("concatWidenedNamed")
  infix def concat[B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = new NonEmptySet(set.concat(suffix))

  // Removing: may remove every element, so a plain Set

  def - (element: A): Set[A]                                 = set - element
  infix def excl(element: A): Set[A]                         = set.excl(element)
  def -- (that: IterableOnce[A]): Set[A]                     = set -- that
  infix def removedAll(that: IterableOnce[A]): Set[A]        = set.removedAll(that)
  infix def diff(that: scala.collection.Set[A]): Set[A]      = set.diff(that)
  def &~ (that: scala.collection.Set[A]): Set[A]             = set &~ that
  infix def intersect(that: scala.collection.Set[A]): Set[A] = set.intersect(that)
  def & (that: scala.collection.Set[A]): Set[A]              = set & that

  // Transforming: one result per element keeps the set non-empty, though it may shrink

  infix def map[B](function: A => B): NonEmptySet[B] = new NonEmptySet(set.map(function))

  /** Each element to a collection, united: may be empty, so a plain `Set`. */
  infix def flatMap[B](function: A => IterableOnce[B]): Set[B] = set.flatMap(function)

  /** Each element to a non-empty set, united: never empty. The inner sets' element type may be narrower than the
    * result's, as `Set#flatMap` allows.
    */
  @targetName("flatMapNonEmptySet")
  infix def flatMap[B](function: A => NonEmptySet[? <: B]): NonEmptySet[B] =
    new NonEmptySet(set.flatMap[B](element => function(element).set))

  /** Each element to a non-empty vector, united: never empty. */
  @targetName("flatMapNonEmptyVec")
  infix def flatMap[B](function: A => NonEmptyVec[B]): NonEmptySet[B] =
    new NonEmptySet(set.flatMap(element => function(element).vector))

  // `Set#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns,
  // branch by branch. An overloaded method converts no function result, so these two take them as `Set#flatMap`'s
  // conversion does: an array, alone or on some branches beside collections on others, and a string, at `Char` or a
  // wider element type.

  @targetName("flatMapArrayOrCollection")
  infix def flatMap[B](function: A => Array[? <: B] | IterableOnce[B]): Set[B] =
    set.flatMap[B](element => NonEmptyVec.collectionOf(function(element)))

  @targetName("flatMapString")
  infix def flatMap[B >: Char](function: A => String): Set[B] =
    set.flatMap[B](element => new WrappedString(function(element)))

  infix def collect[B](partialFunction: PartialFunction[A, B]): Set[B] = set.collect(partialFunction)
  infix def tapEach[U](function: A => U): NonEmptySet[A]               = new NonEmptySet(set.tapEach(function))
  def zipWithIndex: NonEmptySet[(A, Int)]                              = new NonEmptySet(set.zipWithIndex)

  /** Pairs up to the shorter side, which has an element too: never empty. */
  infix def zip[B](that: NonEmptySet[? <: B]): NonEmptySet[(A, B)] = new NonEmptySet(set.zip[B](that.set))

  /** Pairs up to the shorter side, which has an element too: never empty. */
  infix def zip[B](that: NonEmptyVec[B]): NonEmptySet[(A, B)] = new NonEmptySet(set.zip(that.vector))

  /** Pairs up to the shorter side, which may be empty. */
  infix def zip[B](that: IterableOnce[B]): Set[(A, B)] = set.zip(that)

  infix def zipAll[A1 >: A, B](that: Iterable[B], thisElement: A1, thatElement: B): NonEmptySet[(A1, B)] =
    new NonEmptySet(set.zipAll(that, thisElement, thatElement))

  def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptySet[A1], NonEmptySet[A2]) = {
    val (lefts, rights) = set.unzip
    (new NonEmptySet(lefts), new NonEmptySet(rights))
  }

  def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptySet[A1], NonEmptySet[A2], NonEmptySet[A3]) = {
    val (firsts, seconds, thirds) = set.unzip3
    (new NonEmptySet(firsts), new NonEmptySet(seconds), new NonEmptySet(thirds))
  }

  infix def scan[B >: A](initial: B)(operation: (B, B) => B): NonEmptySet[B] =
    new NonEmptySet(set.scan(initial)(operation))

  infix def scanLeft[B](initial: B)(operation: (B, A) => B): NonEmptySet[B] =
    new NonEmptySet(set.scanLeft(initial)(operation))

  infix def scanRight[B](initial: B)(operation: (A, B) => B): NonEmptySet[B] =
    new NonEmptySet(set.scanRight(initial)(operation))

  // Grouping: every group and window holds an element

  infix def groupBy[K](key: A => K): Map[K, NonEmptySet[A]] =
    set.groupBy(key).transform((_, group) => new NonEmptySet(group))

  infix def groupMap[K, B](key: A => K)(function: A => B): Map[K, NonEmptySet[B]] =
    set.groupMap(key)(function).transform((_, group) => new NonEmptySet(group))

  infix def groupMapReduce[K, B](key: A => K)(function: A => B)(reduce: (B, B) => B): Map[K, B] =
    set.groupMapReduce(key)(function)(reduce)

  infix def grouped(size: Int): Iterator[NonEmptySet[A]]            = set.grouped(size).map(new NonEmptySet(_))
  infix def sliding(size: Int): Iterator[NonEmptySet[A]]            = set.sliding(size).map(new NonEmptySet(_))
  infix def sliding(size: Int, step: Int): Iterator[NonEmptySet[A]] = set.sliding(size, step).map(new NonEmptySet(_))

  /** The empty subset included. */
  def subsets(): Iterator[Set[A]] = set.subsets()

  /** `subsets(0)` yields the empty subset. */
  infix def subsets(size: Int): Iterator[Set[A]] = set.subsets(size)

  /** The last tail is empty. */
  def tails: Iterator[Set[A]] = set.tails

  /** The last init is empty. */
  def inits: Iterator[Set[A]] = set.inits

  // Selecting: may keep nothing, so a plain Set

  infix def withFilter(predicate: A => Boolean): NonEmptySet.WithFilter[A] = new NonEmptySet.WithFilter(set, predicate)

  infix def filter(predicate: A => Boolean): Set[A]                                 = set.filter(predicate)
  infix def filterNot(predicate: A => Boolean): Set[A]                              = set.filterNot(predicate)
  infix def partition(predicate: A => Boolean): (Set[A], Set[A])                    = set.partition(predicate)
  infix def partitionMap[A1, A2](function: A => Either[A1, A2]): (Set[A1], Set[A2]) = set.partitionMap(function)
  infix def span(predicate: A => Boolean): (Set[A], Set[A])                         = set.span(predicate)
  infix def splitAt(index: Int): (Set[A], Set[A])                                   = set.splitAt(index)
  infix def take(count: Int): Set[A]                                                = set.take(count)
  infix def takeRight(count: Int): Set[A]                                           = set.takeRight(count)
  infix def takeWhile(predicate: A => Boolean): Set[A]                              = set.takeWhile(predicate)
  infix def drop(count: Int): Set[A]                                                = set.drop(count)
  infix def dropRight(count: Int): Set[A]                                           = set.dropRight(count)
  infix def dropWhile(predicate: A => Boolean): Set[A]                              = set.dropWhile(predicate)
  infix def slice(from: Int, until: Int): Set[A]                                    = set.slice(from, until)
  def tail: Set[A]                                                                  = set.tail
  def init: Set[A]                                                                  = set.init

  // Folding and reducing: an element is always there, so no Option

  infix def fold[A1 >: A](initial: A1)(operation: (A1, A1) => A1): A1  = set.fold(initial)(operation)
  infix def foldLeft[B](initial: B)(operation: (B, A) => B): B         = set.foldLeft(initial)(operation)
  infix def foldRight[B](initial: B)(operation: (A, B) => B): B        = set.foldRight(initial)(operation)
  infix def reduce[B >: A](operation: (B, B) => B): B                  = set.reduce(operation)
  infix def reduceLeft[B >: A](operation: (B, A) => B): B              = set.reduceLeft(operation)
  infix def reduceRight[B >: A](operation: (A, B) => B): B             = set.reduceRight(operation)
  def max[B >: A](using ordering: Ordering[B]): A                      = set.max[B]
  def min[B >: A](using ordering: Ordering[B]): A                      = set.min[B]
  infix def maxBy[B](function: A => B)(using ordering: Ordering[B]): A = set.maxBy(function)
  infix def minBy[B](function: A => B)(using ordering: Ordering[B]): A = set.minBy(function)
  def sum[B >: A](using numeric: Numeric[B]): B                        = set.sum[B]
  def product[B >: A](using numeric: Numeric[B]): B                    = set.product[B]

  // Querying

  infix def count(predicate: A => Boolean): Int                                = set.count(predicate)
  infix def exists(predicate: A => Boolean): Boolean                           = set.exists(predicate)
  infix def forall(predicate: A => Boolean): Boolean                           = set.forall(predicate)
  infix def find(predicate: A => Boolean): Option[A]                           = set.find(predicate)
  infix def collectFirst[B](partialFunction: PartialFunction[A, B]): Option[B] = set.collectFirst(partialFunction)
  infix def foreach[U](function: A => U): Unit                                 = set.foreach(function)

  infix def corresponds[B](that: IterableOnce[B])(predicate: (A, B) => Boolean): Boolean =
    set.corresponds(that)(predicate)

  // Rendering and copying

  def mkString: String                                                      = set.mkString
  infix def mkString(separator: String): String                             = set.mkString(separator)
  infix def mkString(start: String, separator: String, end: String): String = set.mkString(start, separator, end)
  infix def addString(builder: mutable.StringBuilder): builder.type         = set.addString(builder)

  infix def addString(builder: mutable.StringBuilder, separator: String): builder.type =
    set.addString(builder, separator)

  infix def addString(builder: mutable.StringBuilder, start: String, separator: String, end: String): builder.type =
    set.addString(builder, start, separator, end)

  infix def copyToArray[B >: A](destination: Array[B]): Int             = set.copyToArray(destination)
  infix def copyToArray[B >: A](destination: Array[B], start: Int): Int = set.copyToArray(destination, start)

  infix def copyToArray[B >: A](destination: Array[B], start: Int, length: Int): Int =
    set.copyToArray(destination, start, length)

  // The set as a predicate on elements

  infix def andThen[C](function: Boolean => C): A => C = set.andThen(function)
  infix def compose[S](function: S => A): S => Boolean = set.compose(function)
}

object NonEmptySet {

  /** The set of `element` and `elements`. */
  def apply[A](element: A, elements: A*): NonEmptySet[A] =
    new NonEmptySet(Set.newBuilder[A].addOne(element).addAll(elements).result())

  /** `elements` as a non-empty set, or `None` when there are none. A set `Set(...)` would build, of one to four elements
    * or a `HashSet`, is kept as it is; any other collection is rebuilt into one, a sorted set, a list set or a map's
    * key set included, so it tests membership with `==` as a `Set(...)` does.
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

  /** `elements` as the kind of set `Set(...)` builds, the only kind a `NonEmptySet` wraps. A set of one to four elements
    * or a `HashSet` is one already, and is kept, at `A` too when `A` is wider than the type it was built at: it tests
    * membership with `==`, which answers at any type. Anything else is rebuilt from its iterator. Not `Set.from`: it
    * also keeps a list set, which `Set(...)` never builds, and a map's key set, which tests membership with the map's
    * own lookup; an `IntMap`'s throws `ClassCastException` on a key that is not an `Int`.
    */
  private def setOf[A](elements: IterableOnce[A]): Set[A] = elements match {
    // The element type cannot be tested at runtime, and need not be: equality answers at any type.
    case kept: (HashSet[?] | Set.Set1[?] | Set.Set2[?] | Set.Set3[?] | Set.Set4[?]) => kept.asInstanceOf[Set[A]]
    case _                                                                          => Set.from(elements.iterator)
  }

  /** `set` as a non-empty set, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](set: Set[A]): NonEmptySet[A] = new NonEmptySet(set)

  given nonEmptySetCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptySet[A], NonEmptySet[B]] = CanEqual.derived

  // `flatten` and `transpose` depend on the element type, which a member cannot specialize on: overloads that differ
  // only in a context parameter are ambiguous. So they are extensions on the receivers they serve, found here, in the
  // companion. The class declares no member of either name, which would hide them.

  // A set of non-empty sets flattens to a non-empty set. Its rows may hold different element types: sets are
  // invariant, so a set of a `NonEmptySet[Pen]` and a `NonEmptySet[Sheet]` holds rows of a bounded wildcard type, which
  // these wildcards accept, as `Set#flatten` accepts any row it can read as an `IterableOnce[B]`.
  extension [B](nested: NonEmptySet[? <: NonEmptySet[? <: B]]) {

    /** Every inner set's elements: never empty, since each inner set has one. Takes the element type, as
      * `Set#flatten` does, which the invariant inner sets would not otherwise let widen.
      */
    def flatten[C >: B]: NonEmptySet[C] = new NonEmptySet(nested.set.flatMap[C](_.set))
  }

  // A set of non-empty sets transposes to one too.
  extension [B](nested: NonEmptySet[NonEmptySet[B]]) {

    /** Rows to columns, in iteration order. Every inner set must have the same size, as `Set#transpose` requires. Reads
      * each row's set in place, with no intermediate set of sets to hash.
      */
    def transpose: NonEmptySet[NonEmptySet[B]] =
      new NonEmptySet(nested.set.transpose[B](using _.set).map(new NonEmptySet(_)))
  }

  // A set of non-empty vectors flattens to a non-empty set too.
  extension [B](nested: NonEmptySet[NonEmptyVec[B]]) {

    /** Every inner vector's elements, united: never empty, since each inner vector has one. Takes the element type,
      * as `Set#flatten` does.
      */
    @targetName("flattenNonEmptyVecs")
    def flatten[C >: B]: NonEmptySet[C] = new NonEmptySet(nested.set.flatMap[C](_.vector))
  }

  extension [A](elements: NonEmptySet[A]) {

    /** Every inner collection's elements, united: may be empty, so a plain `Set`. */
    def flatten[B](using toIterableOnce: A => IterableOnce[B]): Set[B] = elements.set.flatten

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

    infix def map[B](function: A => B): Set[B] = set.withFilter(predicate).map(function)

    // The standard view's own `flatMap`, so the only overload that keeps the JVM name.
    infix def flatMap[B](function: A => IterableOnce[B]): Set[B] = set.withFilter(predicate).flatMap(function)

    @targetName("flatMapNonEmptySet")
    infix def flatMap[B](function: A => NonEmptySet[? <: B]): Set[B] =
      set.withFilter(predicate).flatMap[B](element => function(element).set)

    @targetName("flatMapNonEmptyVec")
    infix def flatMap[B](function: A => NonEmptyVec[B]): Set[B] =
      set.withFilter(predicate).flatMap(element => function(element).vector)

    @targetName("flatMapArrayOrCollection")
    infix def flatMap[B](function: A => Array[? <: B] | IterableOnce[B]): Set[B] =
      set.withFilter(predicate).flatMap[B](element => NonEmptyVec.collectionOf(function(element)))

    @targetName("flatMapString")
    infix def flatMap[B >: Char](function: A => String): Set[B] =
      set.withFilter(predicate).flatMap[B](element => new WrappedString(function(element)))

    infix def foreach[U](function: A => U): Unit = set.withFilter(predicate).foreach(function)

    infix def withFilter(other: A => Boolean): WithFilter[A] =
      new WithFilter(set, element => predicate(element) && other(element))
  }
}
