package com.magaran.nonempty

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** Every public, non-deprecated method of `Vector` / `Set` is offered, as a member or, for `flatten` and `transpose`,
  * as an extension method in the companion, or excluded here with its reason; and nothing else is offered, except the
  * overloads listed here with theirs. A method or overload a new Scala version adds fails this spec until it is
  * forwarded or excluded on purpose.
  *
  * Entries are a method's name and parameter types, as [[ApiSurface]] reads them.
  */
class ApiCompletenessSpec extends AnyFunSpec with Matchers {

  /** Methods that only make sense on a collection that may be empty: their answer is fixed on a non-empty one. */
  private val meaningless: Map[String, String] = Map(
    "isEmpty"                                      -> "always false",
    "nonEmpty"                                     -> "always true",
    "headOption"                                   -> "always Some: use head",
    "lastOption"                                   -> "always Some: use last",
    "maxOption[_]"                                 -> "always Some: use max",
    "minOption[_]"                                 -> "always Some: use min",
    "maxByOption[_](scala.Function1[_,_])"         -> "always Some: use maxBy",
    "minByOption[_](scala.Function1[_,_])"         -> "always Some: use minBy",
    "reduceOption[_](scala.Function2[_,_,_])"      -> "always Some: use reduce",
    "reduceLeftOption[_](scala.Function2[_,_,_])"  -> "always Some: use reduceLeft",
    "reduceRightOption[_](scala.Function2[_,_,_])" -> "always Some: use reduceRight",
  )

  /** Members that are object or collection plumbing rather than operations on the elements. */
  private val plumbing: Map[String, String] = Map(
    "canEqual(scala.Any)" -> "the Equals protocol behind a collection's equals, which compares across kinds",
    "iterableFactory"     -> "the factory that rebuilds a Vector / Set, not an operation",
    "empty"               -> "an empty collection of the same kind: the opposite of this type",
    "isTraversableAgain"  -> "always true for an immutable collection",
  )

  /** Overloads the standard collection lacks: those that give a more precise result type, and those that take an array
    * or a string, which the standard `flatMap` takes through a conversion that no overloaded method applies.
    */
  private val extraOverloads: Map[String, String] = Map(
    "zip[_](scala.Array[_] | scala.IArray[_] | scala.collection.IterableOnce[_])" ->
      "the standard zip converts an array argument, on any branch, which an overloaded method cannot",
    "zip[_](java.lang.String | scala.Array[_] | scala.IArray[_] | scala.collection.IterableOnce[_])" ->
      "the standard zip converts a string argument, on any branch, which an overloaded method cannot",
    "zip[_](com.magaran.nonempty.NonEmptyIterableOnce[_])" ->
      "zipping with a non-empty collection gives a non-empty result",
    "flatMap[_](scala.Function1[_,com.magaran.nonempty.NonEmptyIterableOnce[_]])" ->
      "flat-mapping to non-empty collections gives a non-empty result",
    "flatMap[_](scala.Function1[_,scala.Array[_] | scala.IArray[_] | scala.collection.IterableOnce[_]])" ->
      "the standard flatMap converts an array result, on any branch, which an overloaded method cannot",
    ("flatMap[_](scala.Function1[_,java.lang.String | scala.Array[_] | scala.IArray[_] | " +
      "scala.collection.IterableOnce[_]])") ->
      "the standard flatMap converts a string result, on any branch, which an overloaded method cannot",
  )

  /** Members that refuse a call at compile time, on both types: the extension methods of the same names, which the
    * `IterableOnce` companion offers every `IterableOnce`, deprecated, would otherwise answer.
    */
  private val refusedOnBoth: Set[String] = Set(
    "isEmpty",
    "nonEmpty",
    "reduceOption[_](scala.Function2[_,_,_])",
    "reduceLeftOption[_](scala.Function2[_,_,_])",
    "reduceRightOption[_](scala.Function2[_,_,_])",
    "toIterator",
    "toStream",
    "toIterable",
    "toTraversable",
    "copyToBuffer[_](scala.collection.mutable.Buffer[_])",
    "/:[_](_)(scala.Function2[_,_,_])",
    ":\\[_](_)(scala.Function2[_,_,_])",
  )

  /** The names every deprecated `IterableOnce` extension method goes by: a member of each type must take each name. */
  private val extensionNames = ApiSurface.memberNames[scala.collection.IterableOnceExtensionMethods[ApiSurface.Element]]

  /** The deprecated `IterableOnce` extension methods' parameter names, by entry. */
  private val extensionParameterNames =
    ApiSurface.parameterNames[scala.collection.IterableOnceExtensionMethods[ApiSurface.Element]]

  private def methodName(entry: String): String = entry.takeWhile(character => character != '[' && character != '(')

  /** Every parameter-name spelling a method of the standard type goes by, by method name. */
  private def spellingsByMethod(standard: Map[String, String]): Map[String, List[String]] =
    standard.toList.groupMap((entry, _) => methodName(entry))((_, names) => names)

  /** The entries both sides have whose parameter names differ: the standard spelling, then this library's. */
  private def misnamed(standard: Map[String, String], own: Map[String, String]): Map[String, (String, String)] =
    own.collect {
      case (entry, ownNames) if standard.get(entry).exists(_ != ownNames) => entry -> (standard(entry), ownNames)
    }

  /** Of `entries`, overloads or refusals the standard type does not declare as such, those whose parameter names match
    * no method of the same name there: what a named argument in the standard spelling would miss.
    */
  private def misnamedBesides(
    standard: Map[String, String],
    own: Map[String, String],
    entries: Set[String],
  ): Map[String, String] = {
    val spellings = spellingsByMethod(standard)
    entries.toList.collect {
      case entry if !spellings.getOrElse(methodName(entry), Nil).contains(own(entry)) => entry -> own(entry)
    }.toMap
  }

  describe("ApiSurface") {
    it("tells overloads of one name and arity apart") {
      val api     = ApiSurface.publicMethods[ApiCompletenessSpec.TwoUnaryOverloads]
      val offered = ApiSurface.extensionMethods[ApiCompletenessSpec.OneForwarder.type]
      api shouldBe Set("measure(scala.Int)", "measure(java.lang.String)")
      api.diff(offered) shouldBe Set("measure(java.lang.String)")
      offered.diff(api) shouldBe empty
    }

    it("tells overloads that differ only in a type argument apart") {
      val api     = ApiSurface.publicMethods[ApiCompletenessSpec.TwoListOverloads]
      val offered = ApiSurface.extensionMethods[ApiCompletenessSpec.OneListForwarder.type]
      api shouldBe Set(
        "emit(scala.collection.immutable.List[java.lang.String])",
        "emit(scala.collection.immutable.List[scala.Int])",
      )
      api.diff(offered) shouldBe Set("emit(scala.collection.immutable.List[java.lang.String])")
    }

    it("tells overloads that differ only in their type parameters apart, the extension's own left out") {
      val api     = ApiSurface.publicMethods[ApiCompletenessSpec.TwoConcatOverloads[ApiSurface.Element]]
      val offered = ApiSurface.extensionMethods[ApiCompletenessSpec.OneConcatForwarder.type]
      api shouldBe Set("concat(scala.collection.IterableOnce[_])", "concat[_](scala.collection.IterableOnce[_])")
      offered shouldBe Set("concat(scala.collection.IterableOnce[_])")
      api.diff(offered) shouldBe Set("concat[_](scala.collection.IterableOnce[_])")
    }

    it("counts only the public forwarders as offered") {
      ApiSurface.extensionMethods[ApiCompletenessSpec.PackagePrivateForwarder.type] shouldBe empty
    }

    it("reads a public inline method as API, so a standard one cannot go unforwarded") {
      val api     = ApiSurface.publicMethods[ApiCompletenessSpec.WithInlineMethod]
      val offered = ApiSurface.publicMethods[ApiCompletenessSpec.WithoutInlineMethod]
      api.diff(offered) shouldBe Set("positions")
    }
  }

  describe("infix declarations") {
    it("finds an alphanumeric method that takes a parameter and is not declared infix") {
      ApiSurface.notInfixMembers[ApiCompletenessSpec.InfixFixture] shouldBe Set("measured")
    }

    it("declares every alphanumeric method that takes a parameter infix, as the standard collections accept it") {
      ApiSurface.notInfixMembers[NonEmptyVec[Any]] shouldBe empty
      ApiSurface.notInfixMembers[NonEmptySet[Any]] shouldBe empty
      ApiSurface.notInfixExtensions[NonEmptyVec.type] shouldBe empty
      ApiSurface.notInfixExtensions[NonEmptySet.type] shouldBe empty
      ApiSurface.notInfixMembers[NonEmptyVec.WithFilter[Any]] shouldBe empty
      ApiSurface.notInfixMembers[NonEmptySet.WithFilter[Any]] shouldBe empty
    }
  }

  describe("NonEmptyIterableOnce") {
    it("brings no method beyond IterableOnce's, only refusals") {
      ApiSurface.publicMethods[NonEmptyIterableOnce[ApiSurface.Element]] -- refusedOnBoth shouldBe
        ApiSurface.publicMethods[IterableOnce[ApiSurface.Element]]
      ApiSurface.refusedMethods[NonEmptyIterableOnce[ApiSurface.Element]] shouldBe refusedOnBoth
    }
  }

  describe("NonEmptyVec") {
    val vectorApi = ApiSurface.publicMethods[Vector[ApiSurface.Element]]
    val offered =
      ApiSurface.publicMethods[NonEmptyVec[ApiSurface.Element]] -- ApiSurface
        .refusedMethods[NonEmptyVec[ApiSurface.Element]] ++
        ApiSurface.extensionMethods[NonEmptyVec.type]
    val excluded = meaningless ++ plumbing + ("className" -> "the name toString prints, not an operation")
    val extras = extraOverloads ++ Map(
      "patch[_](scala.Int,com.magaran.nonempty.NonEmptyIterableOnce[_],scala.Int)" ->
        "patching in a non-empty collection gives a non-empty result: its elements are all inserted",
      "patch[_](scala.Int,scala.Array[_] | scala.IArray[_] | scala.collection.IterableOnce[_],scala.Int)" ->
        "the standard patch converts an array replacement, on any branch, which an overloaded method cannot",
      ("patch[_](scala.Int,java.lang.String | scala.Array[_] | scala.IArray[_] | " +
        "scala.collection.IterableOnce[_],scala.Int)") ->
        "the standard patch converts a string replacement, on any branch, which an overloaded method cannot",
    )

    it("declares only flatten and transpose as extension methods, in its companion") {
      ApiSurface.extensionMethods[NonEmptyVec.type] shouldBe Set("flatten[_]", "transpose[_]")
    }

    it("refuses at compile time what the deprecated IterableOnce extensions would otherwise answer") {
      ApiSurface.refusedMethods[NonEmptyVec[ApiSurface.Element]] shouldBe refusedOnBoth
    }

    it("finds a member, offered or refused, for every deprecated IterableOnce extension method") {
      extensionNames.diff(ApiSurface.memberNames[NonEmptyVec[ApiSurface.Element]]) shouldBe empty
    }

    it("names each parameter as Vector does, so a named argument reaches the same method") {
      val vectorNames = ApiSurface.parameterNames[Vector[ApiSurface.Element]]
      val ownNames    = ApiSurface.parameterNames[NonEmptyVec[ApiSurface.Element]]
      val refused     = ApiSurface.refusedMethods[NonEmptyVec[ApiSurface.Element]]
      misnamed(vectorNames, ownNames -- refused) shouldBe empty
      misnamedBesides(vectorNames, ownNames, extras.keySet) shouldBe empty
    }

    it("names each refusal's parameters as the extension it refuses, so a named argument is refused too") {
      val ownNames = ApiSurface.parameterNames[NonEmptyVec[ApiSurface.Element]]
      val refused  = ApiSurface.refusedMethods[NonEmptyVec[ApiSurface.Element]]
      misnamedBesides(extensionParameterNames, ownNames, refused) shouldBe empty
    }

    it("names its guard's parameters as the standard WithFilter does") {
      val standard = ApiSurface.parameterNames[scala.collection.WithFilter[ApiSurface.Element, Vector]]
      val own      = ApiSurface.parameterNames[NonEmptyVec.WithFilter[ApiSurface.Element]]
      misnamed(standard, own) shouldBe empty
      misnamedBesides(standard, own, own.keySet -- standard.keySet) shouldBe empty
    }

    it("reads both surfaces, one entry per overload") {
      val sample = Set(
        "map[_](scala.Function1[_,_])",
        "scan[_](_)(scala.Function2[_,_,_])",
        "head",
        "indexOf[_](_)",
        "indexOf[_](_,scala.Int)",
        "lengthCompare(scala.Int)",
        "lengthCompare(scala.collection.Iterable[_])",
      )
      sample.diff(vectorApi) shouldBe empty
      sample.diff(offered) shouldBe empty
    }

    it("offers every public Vector method and overload it does not exclude") {
      vectorApi.diff(offered).diff(excluded.keySet) shouldBe empty
    }

    it("offers nothing Vector does not have, except the listed overloads") {
      offered.diff(vectorApi) shouldBe extras.keySet
    }

    it("excludes only methods Vector has and that it does not offer") {
      excluded.keySet.diff(vectorApi) shouldBe empty
      excluded.keySet.intersect(offered) shouldBe empty
    }
  }

  describe("NonEmptySet") {
    val setApi = ApiSurface.publicMethods[Set[ApiSurface.Element]]
    val offered =
      ApiSurface.publicMethods[NonEmptySet[ApiSurface.Element]] -- ApiSurface
        .refusedMethods[NonEmptySet[ApiSurface.Element]] ++
        ApiSurface.extensionMethods[NonEmptySet.type]
    val excluded = meaningless ++ plumbing
    val extras   = extraOverloads

    it("declares only flatten and transpose as extension methods, in its companion") {
      ApiSurface.extensionMethods[NonEmptySet.type] shouldBe Set("flatten[_]", "transpose[_]")
    }

    it("refuses at compile time what the deprecated IterableOnce extensions would otherwise answer") {
      // Set has no sameElements member: only the deprecated extension, which a Vector's own member hides.
      ApiSurface.refusedMethods[NonEmptySet[ApiSurface.Element]] shouldBe
        refusedOnBoth + "sameElements[_](scala.collection.IterableOnce[_])"
    }

    it("finds a member, offered or refused, for every deprecated IterableOnce extension method") {
      extensionNames.diff(ApiSurface.memberNames[NonEmptySet[ApiSurface.Element]]) shouldBe empty
    }

    it("names each parameter as Set does, so a named argument reaches the same method") {
      val setNames = ApiSurface.parameterNames[Set[ApiSurface.Element]]
      val ownNames = ApiSurface.parameterNames[NonEmptySet[ApiSurface.Element]]
      val refused  = ApiSurface.refusedMethods[NonEmptySet[ApiSurface.Element]]
      misnamed(setNames, ownNames -- refused) shouldBe empty
      misnamedBesides(setNames, ownNames, extras.keySet) shouldBe empty
    }

    it("names each refusal's parameters as the extension it refuses, so a named argument is refused too") {
      val ownNames = ApiSurface.parameterNames[NonEmptySet[ApiSurface.Element]]
      val refused  = ApiSurface.refusedMethods[NonEmptySet[ApiSurface.Element]]
      misnamedBesides(extensionParameterNames, ownNames, refused) shouldBe empty
    }

    it("names its guard's parameters as the standard WithFilter does") {
      val standard = ApiSurface.parameterNames[scala.collection.WithFilter[ApiSurface.Element, Set]]
      val own      = ApiSurface.parameterNames[NonEmptySet.WithFilter[ApiSurface.Element]]
      misnamed(standard, own) shouldBe empty
      misnamedBesides(standard, own, own.keySet -- standard.keySet) shouldBe empty
    }

    it("reads both surfaces, one entry per overload") {
      val sample = Set(
        "map[_](scala.Function1[_,_])",
        "apply(_)",
        "subsets()",
        "subsets(scala.Int)",
        "head",
        "++(scala.collection.IterableOnce[_])",
        "++[_](scala.collection.IterableOnce[_])",
        "concat(scala.collection.IterableOnce[_])",
        "concat[_](scala.collection.IterableOnce[_])",
      )
      sample.diff(setApi) shouldBe empty
      sample.diff(offered) shouldBe empty
    }

    it("offers every public Set method and overload it does not exclude") {
      setApi.diff(offered).diff(excluded.keySet) shouldBe empty
    }

    it("offers nothing Set does not have, except the listed overloads") {
      offered.diff(setApi) shouldBe extras.keySet
    }

    it("excludes only methods Set has and that it does not offer") {
      excluded.keySet.diff(setApi) shouldBe empty
      excluded.keySet.intersect(offered) shouldBe empty
    }
  }
}

object ApiCompletenessSpec {

  /** Two overloads of one name and arity, for the check that [[ApiSurface]] keeps them apart. */
  final class TwoUnaryOverloads {
    def measure(count: Int): Int   = count
    def measure(text: String): Int = text.length
  }

  /** One alphanumeric method declared `infix`, one not, and one without a parameter, which needs no `infix`. */
  final class InfixFixture {
    infix def joined(other: String): String = other
    def measured(other: String): Int        = other.length
    def size: Int                           = 0
  }

  /** Wraps the class, so its forwarder is an extension that a member of the same name cannot shadow. */
  final class Forwarded(val inner: TwoUnaryOverloads)

  /** Forwards one of the two overloads only. */
  object OneForwarder {
    extension (fixture: Forwarded) {
      def measure(count: Int): Int = fixture.inner.measure(count)
    }
  }

  /** Two overloads that differ only in their parameter's type argument, kept apart on the JVM by `@targetName`. */
  final class TwoListOverloads {
    @scala.annotation.targetName("emitTexts")
    def emit(texts: List[String]): Int = texts.size
    def emit(numbers: List[Int]): Int  = numbers.size
  }

  /** Wraps the class, so its forwarders are extensions that a member of the same name cannot shadow. */
  final class ListForwarded(val inner: TwoListOverloads)

  /** Forwards the `List[Int]` overload only. */
  object OneListForwarder {
    extension (fixture: ListForwarded) {
      def emit(numbers: List[Int]): Int = fixture.inner.emit(numbers)
    }
  }

  /** Two overloads that differ only in a type parameter, as a `Set`'s exact and widening `concat` do. */
  final class TwoConcatOverloads[A] {
    def concat(suffix: IterableOnce[A]): Int = suffix.iterator.size
    @scala.annotation.targetName("concatWidened")
    def concat[B >: A](suffix: IterableOnce[B]): Int = suffix.iterator.size
  }

  /** Wraps the class, so its forwarder is an extension that a member of the same name cannot shadow. */
  final class ConcatForwarded[A](val inner: TwoConcatOverloads[A])

  /** Forwards the exact overload only, from an extension with a type parameter of its own. */
  object OneConcatForwarder {
    extension [A](fixture: ConcatForwarded[A]) {
      def concat(suffix: IterableOnce[A]): Int = fixture.inner.concat(suffix)
    }
  }

  /** A callable public `inline` method, as a later standard library could add one. */
  final class WithInlineMethod {
    inline def positions: Vector[Int] = Vector(0)
  }

  /** The same surface without it. */
  trait WithoutInlineMethod

  /** Forwards both overloads, but only to this package: no consumer can call either. */
  object PackagePrivateForwarder {
    extension (fixture: ListForwarded) {
      private[nonempty] def emit(numbers: List[Int]): Int = fixture.inner.emit(numbers)
      @scala.annotation.targetName("emitTexts")
      private[nonempty] def emit(texts: List[String]): Int = fixture.inner.emit(texts)
    }
  }
}
