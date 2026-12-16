package ca.schwitzer.scaladon.codec

import io.circe.*

import ca.schwitzer.scaladon.domain.*

trait DiscoveryCodecs extends AccountCodecs with StatusCodecs with SharedEntityCodecs:

  given Decoder[SearchResults] = Decoder.instance { cursor =>
    for
      accounts <- cursor.get[Option[List[Account]]]("accounts").map(_.getOrElse(Nil))
      statuses <- cursor.get[Option[List[Status]]]("statuses").map(_.getOrElse(Nil))
      hashtags <- cursor.get[Option[List[Tag]]]("hashtags").map(_.getOrElse(Nil))
    yield SearchResults(accounts, statuses, hashtags)
  }
