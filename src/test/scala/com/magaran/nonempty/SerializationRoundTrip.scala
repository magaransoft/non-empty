package com.magaran.nonempty

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/** Writes a value with Java serialization and reads it back, as a value sent between JVMs would be. */
object SerializationRoundTrip {

  def apply[A](value: A): A = {
    val bytes  = new ByteArrayOutputStream()
    val output = new ObjectOutputStream(bytes)
    output.writeObject(value)
    output.close()
    new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray)).readObject().asInstanceOf[A]
  }
}
