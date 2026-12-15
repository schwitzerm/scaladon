package ca.schwitzer.scaladon.codec

import io.circe.*

import ca.schwitzer.scaladon.domain.*

trait AsyncRefreshCodecs extends PrimitiveCodecs:

  given Decoder[AsyncRefreshState] = Decoder.decodeString.emap(value =>
    AsyncRefreshState.fromWire(value).toRight(s"Unknown async refresh state '$value'")
  )

  given Decoder[AsyncRefreshStatus] = Decoder.instance { cursor =>
    for
      id          <- cursor.get[String]("id")
      status      <- cursor.get[AsyncRefreshState]("status")
      resultCount <- cursor.get[Option[Int]]("result_count")
    yield AsyncRefreshStatus(id, status, resultCount)
  }
