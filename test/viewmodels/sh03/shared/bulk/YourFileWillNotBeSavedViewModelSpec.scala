/*
 * Copyright 2025 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package viewmodels.sh03.shared.bulk

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import play.api.i18n.{DefaultMessagesApi, Lang, Messages, MessagesImpl}
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.{InDays, Today, Tomorrow}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.sh03.shared.bulk.YourFileWillNotBeSavedViewModel

import java.time.LocalTime

class YourFileWillNotBeSavedViewModelSpec extends AnyWordSpec with Matchers {

  private implicit val messages: Messages = MessagesImpl(
    Lang("en"),
    new DefaultMessagesApi(Map("en" -> Map(
      "yourFileWillNotBeSaved.availableFor"           -> "Your draft will be available to edit for {0} days.",
      "yourFileWillNotBeSaved.availableUntilTomorrow" -> "Your draft will be available to edit until {0} tomorrow.",
      "yourFileWillNotBeSaved.availableUntilToday"    -> "Your draft will be available to edit until {0} today."
    )))
  )

  private val call = Call("GET", "/continue")

  "draftAvailability" should {

    "show the number of days left" in {
      YourFileWillNotBeSavedViewModel(InDays(25), call).draftAvailability shouldBe "Your draft will be available to edit for 25 days."
    }

    "show the time tomorrow using a 12 hour clock without a leading zero" in {
      YourFileWillNotBeSavedViewModel(Tomorrow(LocalTime.of(8, 0)), call).draftAvailability shouldBe "Your draft will be available to edit until 8:00am tomorrow."
    }

    "show the time today using a 12 hour clock" in {
      YourFileWillNotBeSavedViewModel(Today(LocalTime.of(23, 30)), call).draftAvailability shouldBe "Your draft will be available to edit until 11:30pm today."
    }
  }
}
