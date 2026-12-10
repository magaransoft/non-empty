package com.magaran.nonempty

import scala.quoted.*

/** A type's API, read at compile time, as `name/shape` entries: the method's name, then the size of each of its
  * parameter clauses. Type parameter clauses and `using` / `implicit` clauses are left out, so a forwarder matches the
  * method it forwards even when it names its context parameters differently or turns them into `using` clauses.
  *
  * `scan/1,1` is `scan(initial)(operation)`; `head/` takes no parameter clause; `subsets/0` takes an empty one.
  */
object ApiSurface {

  /** The public, non-deprecated methods of `T`, other than those it inherits from `Any`, `AnyRef` and `Matchable`
    * unchanged. Overrides of `equals`, `hashCode` and `toString` are listed.
    */
  inline def publicMethods[T]: Set[String] = ${ publicMethodsImpl[T] }

  /** The extension methods declared in the object whose singleton type is `T`, the receiver clause dropped. */
  inline def extensionMethods[T]: Set[String] = ${ extensionMethodsImpl[T] }

  private def publicMethodsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val deprecated      = TypeRepr.of[scala.deprecated].typeSymbol
    val inheritedOwners = Set(defn.AnyClass, defn.ObjectClass, TypeRepr.of[Matchable].typeSymbol)
    val entries = TypeRepr
      .of[T]
      .typeSymbol
      .methodMembers
      .filter { method =>
        !method.flags.is(Flags.Private) && !method.flags.is(Flags.Protected) && !method.flags.is(Flags.Local) &&
        !method.flags.is(Flags.Synthetic) && !method.flags.is(Flags.Artifact) && method.privateWithin.isEmpty &&
        method.protectedWithin.isEmpty && !inheritedOwners.contains(method.owner) && !method.isClassConstructor &&
        !method.hasAnnotation(deprecated) && !method.name.contains("$")
      }
      .map(method => entry(method, dropReceiver = false))
    Expr(entries.toSet)
  }

  private def extensionMethodsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val entries = TypeRepr
      .of[T]
      .typeSymbol
      .declaredMethods
      .filter(_.flags.is(Flags.ExtensionMethod))
      .map(method => entry(method, dropReceiver = true))
    Expr(entries.toSet)
  }

  private def entry(using Quotes)(method: quotes.reflect.Symbol, dropReceiver: Boolean): String = {
    import quotes.reflect.*
    val termClauses = method.paramSymss
      .filter(clause => clause.forall(_.isTerm))
      .filterNot(clause =>
        clause.exists(parameter => parameter.flags.is(Flags.Given) || parameter.flags.is(Flags.Implicit))
      )
    val clauses = if (dropReceiver) termClauses.drop(1) else termClauses
    s"${method.name}/${clauses.map(_.size).mkString(",")}"
  }
}
