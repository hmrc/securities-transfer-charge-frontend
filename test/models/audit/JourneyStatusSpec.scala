/*
 * Copyright 2026 HM Revenue & Customs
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

package models.audit

import org.scalacheck.Arbitrary.arbitrary
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks
import play.api.libs.json.{JsError, JsString, JsSuccess, Json}
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.JourneyStatus

class JourneyStatusSpec extends AnyFreeSpec with Matchers with ScalaCheckPropertyChecks {

  "JourneyStatus" - {

    "must only allow Start, Continue, SubmitSuccess and SubmitFailure" in {
      JourneyStatus.values.map(_.toString) mustBe Seq("Start", "Continue", "SubmitSuccess", "SubmitFailure")
      JsString("Submit").validate[JourneyStatus] mustBe JsError("error.invalid")
    }

    JourneyStatus.values.foreach { journeyStatus =>

      s"must serialise and deserialize correctly for [$journeyStatus]" in {

        val json = Json.toJson(journeyStatus)

        json mustBe JsString(journeyStatus.toString)

        json.validate[JourneyStatus] mustBe JsSuccess(journeyStatus)
      }
    }

    "must reject invalid values" in {

      val validValues = JourneyStatus.values.map(_.toString).toSet

      forAll(arbitrary[String]) { value =>

        val result = JsString(value).validate[JourneyStatus]

        if (validValues.contains(value)) {
          result mustBe JsSuccess(JourneyStatus.values.find(_.toString == value).get)
        } else {
          result mustBe JsError("error.invalid")
        }
      }
    }

    JourneyStatus.values.foreach { journeyStatus =>

      s"must be present in enumerable mapping [$journeyStatus]" in {
        JourneyStatus.enumerable.withName(journeyStatus.toString) mustBe Some(journeyStatus)
      }
    }

    "must return None for invalid enumerable values" in {
      JourneyStatus.enumerable.withName("non-existent-value") mustBe None
    }
  }
}