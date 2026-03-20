package ru.tpu.project.infra.crypto

import java.nio.charset.StandardCharsets

import ru.tpu.project.core.algebra.crypto.Hasher

import de.mkammerer.argon2.Argon2Factory

object Argon2Hasher:
  def impl: Hasher = new Hasher {
    private val charset = StandardCharsets.UTF_8

    override def hash(value: String): String =
      Argon2Factory.create().hash(10, 65536, 1, value.toCharArray, charset)

    override def verify(hash: String, value: String): Boolean =
      Argon2Factory.create().verify(hash, value.toCharArray, charset)
  }

  // def findParameters[F[_]] TODO
