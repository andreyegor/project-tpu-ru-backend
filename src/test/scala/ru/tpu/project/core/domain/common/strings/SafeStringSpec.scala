package ru.tpu.project.core.domain.common.strings

import munit.FunSuite

class SafeStringSpec extends FunSuite:
  test("accepts clean text within bounds") {
    val result = SafeString.from[0, 20]("Привет, мир")

    assert(result.isRight, "Expected clean text to pass profanity check")
    assertEquals(result.toOption.map(_.value), Some("Привет, мир"))
  }

  test("rejects text containing profanity") {
    val words = List("ебать", "пизда", "хуй", "мудак")
    val results = words.map(word => word -> SafeString.from[0, 20](word))

    assert(
      results.exists(_._2.isLeft),
      s"Expected profanity to be rejected, got results: ${results}"
    )
  }
