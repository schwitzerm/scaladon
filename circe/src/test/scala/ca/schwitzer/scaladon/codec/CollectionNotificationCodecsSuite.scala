package ca.schwitzer.scaladon.codec

import io.circe.parser.decode
import munit.FunSuite

import ca.schwitzer.scaladon.codec.Codecs.given
import ca.schwitzer.scaladon.domain.{
  Collection,
  CollectionItem,
  CollectionItemState,
  CollectionWithAccounts,
  Notification,
  ShallowTag
}

class CollectionNotificationCodecsSuite extends FunSuite:

  private val minimalAccount: String =
    """{"id":"1","username":"alice","acct":"alice","display_name":"Alice","note":"",
      |"avatar":"https://x/a.png","header":"https://x/h.png","created_at":"2017-04-05T12:00:00.000Z"}""".stripMargin

  private val minimalStatus: String =
    s"""{"id":"9","uri":"https://x/users/alice/statuses/9","account":$minimalAccount,
       |"content":"<p>hi</p>","created_at":"2019-11-05T13:23:09.000Z","visibility":"public",
       |"reblogs_count":0,"favourites_count":0}""".stripMargin

  private def collectionPayload(tagJson: String): String =
    s"""{
       |  "id": "123",
       |  "account_id": "1",
       |  "uri": "https://x/collections/123",
       |  "url": null,
       |  "name": "Cats",
       |  "description": "",
       |  "language": null,
       |  "local": true,
       |  "sensitive": false,
       |  "discoverable": true,
       |  "tag": $tagJson,
       |  "item_count": 2,
       |  "items": [
       |    { "id": "7", "account_id": "1", "state": "accepted", "created_at": "2025-01-01T00:00:00.000Z" }
       |  ],
       |  "created_at": "2025-01-01T00:00:00.000Z",
       |  "updated_at": "2025-01-02T00:00:00.000Z"
       |}""".stripMargin

  test("a collection decodes its items and normalises null and empty optionals") {
    val collection = decode[Collection](collectionPayload("null")).toOption.get
    assertEquals(collection.id.value, "123")
    assertEquals(collection.url, None)
    assertEquals(collection.description, None)
    assertEquals(collection.language, None)
    assertEquals(collection.tag, None)
    assertEquals(collection.itemCount, 2)
    assertEquals(collection.items.map(_.state), List(CollectionItemState.Accepted))
  }

  test("a collection item with a null account_id decodes to None") {
    val json =
      """{"id":"7","account_id":null,"state":"pending","created_at":"2025-01-01T00:00:00.000Z"}"""
    val item = decode[CollectionItem](json).toOption.get
    assertEquals(item.accountId, None)
    assertEquals(item.state, CollectionItemState.Pending)
  }

  test("an unknown collection item state fails decoding") {
    val json =
      """{"id":"7","account_id":"1","state":"invited","created_at":"2025-01-01T00:00:00.000Z"}"""
    assert(decode[CollectionItem](json).isLeft)
  }

  test("a collection with accounts decodes the owner alongside the collection") {
    val json   = s"""{"accounts":[$minimalAccount],"collection":${collectionPayload("null")}}"""
    val result = decode[CollectionWithAccounts](json).toOption.get
    assertEquals(result.accounts.map(_.id.value), List("1"))
    assertEquals(result.collection.name, "Cats")
  }

  test("a notification decodes a fallback and keeps a null status and collection as None") {
    val json =
      s"""{"id":"42","type":"added_to_collection","group_key":null,
         |"created_at":"2025-01-03T00:00:00.000Z","account":$minimalAccount,
         |"status":null,"collection":null,
         |"fallback":{"title":"New thing","summary":null,"details":null}}""".stripMargin
    val notification = decode[Notification](json).toOption.get
    assertEquals(notification.kind, "added_to_collection")
    assertEquals(notification.groupKey, None)
    assertEquals(notification.status, None)
    assertEquals(notification.collection, None)
    assertEquals(notification.fallback.map(_.title), Some("New thing"))
  }

  test("a notification decodes an embedded status") {
    val json =
      s"""{"id":"42","type":"mention","created_at":"2025-01-03T00:00:00.000Z",
         |"account":$minimalAccount,"status":$minimalStatus}""".stripMargin
    val notification = decode[Notification](json).toOption.get
    assertEquals(notification.status.map(_.id.value), Some("9"))
    assertEquals(notification.collection, None)
    assertEquals(notification.fallback, None)
  }

  test("a collection decodes an embedded shallow tag and a notification decodes an embedded collection") {
    val taggedCollection = collectionPayload("""{ "name": "cats", "url": "https://x/tags/cats" }""")
    val collection       = decode[Collection](taggedCollection).toOption.get
    assertEquals(collection.tag, Some(ShallowTag("cats", "https://x/tags/cats")))

    val json =
      s"""{"id":"43","type":"added_to_collection","created_at":"2025-01-03T00:00:00.000Z",
         |"account":$minimalAccount,"collection":$taggedCollection}""".stripMargin
    val notification = decode[Notification](json).toOption.get
    assertEquals(notification.collection.map(_.name), Some("Cats"))
    assertEquals(notification.collection.flatMap(_.tag), Some(ShallowTag("cats", "https://x/tags/cats")))
  }
