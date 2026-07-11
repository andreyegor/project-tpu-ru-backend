package ru.tpu.project.core.domain.common.pgvector

import com.pgvector.PGvector
import doobie.*
import org.postgresql.util.PGobject

opaque type PgVector = Array[Double]

object PgVector:
  def apply(arr: Array[Double]): PgVector = arr
  extension (v: PgVector) def toArray: Array[Double] = v
  extension (a: PgVector)
    infix def similarity(b: PgVector): Double =
      val n1 = math.sqrt(a.map(x => x * x).sum)
      val n2 = math.sqrt(b.map(x => x * x).sum)
      if n1 == 0 || n2 == 0 then
        0.0
      else
        a.zip(b).map((x, y) => x * y).sum / (n1 * n2)

  given Meta[PgVector] =
    Meta.Advanced.other[PGobject]("vector").timap[PgVector](pgObj => PgVector(new PGvector(pgObj.getValue).toArray.map(_.toDouble)))(arr =>
      val obj = new PGobject()
      obj.setType("vector")
      obj.setValue(new PGvector(arr.toArray.map(_.toFloat)).toString)
      obj
    )
