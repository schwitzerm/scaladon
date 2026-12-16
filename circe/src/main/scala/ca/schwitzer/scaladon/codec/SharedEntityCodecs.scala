package ca.schwitzer.scaladon.codec

import java.time.Instant

import io.circe.*

import ca.schwitzer.scaladon.domain.*

import DecoderSupport.*

trait SharedEntityCodecs extends PrimitiveCodecs:

  given Decoder[ShallowTag] = Decoder.forProduct2("name", "url")(ShallowTag.apply)

  given Decoder[TagHistory] = Decoder.instance { cursor =>
    for
      day      <- cursor.get[String]("day")
      uses     <- cursor.get[Int]("uses")(using intLike)
      accounts <- cursor.get[Int]("accounts")(using intLike)
    yield TagHistory(day, uses, accounts)
  }

  given Decoder[Tag] = Decoder.instance { cursor =>
    for
      name      <- cursor.get[String]("name")
      url       <- cursor.get[String]("url")
      history   <- cursor.get[Option[List[TagHistory]]]("history").map(_.getOrElse(Nil))
      following <- cursor.get[Option[Boolean]]("following")
    yield Tag(name, url, history, following)
  }

  given Decoder[PollOption] = Decoder.forProduct2("title", "votes_count")(PollOption.apply)

  given Decoder[Poll] = Decoder.instance { cursor =>
    for
      id          <- cursor.get[Id]("id")
      expiresAt   <- cursor.get[Option[Instant]]("expires_at")
      expired     <- cursor.get[Boolean]("expired")
      multiple    <- cursor.get[Boolean]("multiple")
      votesCount  <- cursor.get[Int]("votes_count")
      votersCount <- cursor.get[Option[Int]]("voters_count")
      voted       <- cursor.get[Option[Boolean]]("voted")
      ownVotes    <- cursor.get[Option[List[Int]]]("own_votes")
      options     <- cursor.get[List[PollOption]]("options")
    yield Poll(id, expiresAt, expired, multiple, votesCount, votersCount, voted, ownVotes, options)
  }
