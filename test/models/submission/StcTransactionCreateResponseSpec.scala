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

package models.submission

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import play.api.libs.json.{JsObject, Json}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.StcTransactionCreateResponse.given
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.*

class StcTransactionCreateResponseSpec extends AnyWordSpec with Matchers:

  private val charges = Json.arr(
    Json.obj("recordId" -> 1, "utrn" -> "u", "chargeTypeDescription" -> "d", "chargeReference" -> "r",
      "chargeType" -> "STF", "chargeAmount" -> 10, "chargeDueDate" -> "2026-04-30"),
    Json.obj("recordId" -> 2, "errorCode" -> "500", "errorText" -> "boom")
  )

  private val expected = StcTransactionCreateProcessed(StcTransactionCreateProcessedBody(List(
    StcChargeSuccess(1, "u", "d", "r", "STF", BigDecimal(10), "2026-04-30"),
    StcChargeFailure(2, "500", "boom")
  )))

  private def created(success: JsObject) = Json.obj("success" -> success)

  "StcTransactionCreateProcessed JSON" should {
    "read the submissions service's 201 body, which has no processingDate" in {
      created(Json.obj("charges" -> charges)).as[StcTransactionCreateProcessed] shouldBe expected
    }

    "ignore a processingDate, so a submissions service that still sends one can be read" in {
      created(Json.obj("processingDate" -> "2026-12-02", "charges" -> charges)).as[StcTransactionCreateProcessed] shouldBe expected
    }
  }
