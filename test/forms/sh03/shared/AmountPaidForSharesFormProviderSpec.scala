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

package forms.sh03.shared

import forms.behaviours.CurrencyFieldBehaviours
import org.scalacheck.Gen
import play.api.data.FormError
import uk.gov.hmrc.securitiestransferchargefrontend.config.CurrencyFormatter.currencyFormat
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.AmountPaidForSharesFormProvider

import scala.math.BigDecimal.RoundingMode

class AmountPaidForSharesFormProviderSpec extends CurrencyFieldBehaviours {

  private val affinityKeys: Seq[String] = Seq("agent", "org")

  ".value" - {

    affinityKeys.foreach { key =>

      s"when affinityKey is $key" - {

        val form = new AmountPaidForSharesFormProvider()(affinityKey = key)

        val fieldName = "value"

        val minimum = BigDecimal("1")
        val maximum = BigDecimal("999999999")

        val validDataGenerator =
          Gen
            .chooseNum(1, maximum.toInt)
            .map(BigDecimal(_).setScale(2, RoundingMode.HALF_UP))
            .map(_.toString)

        behave like fieldThatBindsValidData(
          form,
          fieldName,
          validDataGenerator
        )

        behave like currencyField(
          form,
          fieldName,
          nonNumericError = FormError(fieldName, s"$key.sh03.amountPaidForShares.error.nonNumeric"),
          invalidNumericError = FormError(fieldName, s"$key.sh03.amountPaidForShares.error.invalidNumeric")
        )

        behave like currencyFieldWithMaximum(
          form,
          fieldName,
          maximum,
          FormError(fieldName, s"$key.sh03.amountPaidForShares.error.aboveMaximum", Seq(currencyFormat(maximum)))
        )

        behave like currencyFieldWithMinimum(
          form,
          fieldName,
          minimum,
          FormError(fieldName, s"$key.sh03.amountPaidForShares.error.belowMinimum", Seq(currencyFormat(minimum)))
        )

        behave like mandatoryField(
          form,
          fieldName,
          requiredError = FormError(fieldName, s"$key.sh03.amountPaidForShares.error.required")
        )

        "must not bind a negative value" in {
          val result = form.bind(Map(fieldName -> "-5")).apply(fieldName)
          result.errors mustEqual Seq(FormError(fieldName, s"$key.sh03.amountPaidForShares.error.negative"))
        }

        "must bind the minimum value" in {
          val result = form.bind(Map(fieldName -> "1")).apply(fieldName)
          result.errors mustBe empty
        }

        "must bind a value with commas" in {
          val result = form.bind(Map(fieldName -> "1,000.50")).apply(fieldName)
          result.errors mustBe empty
        }
      }
    }
  }
}
