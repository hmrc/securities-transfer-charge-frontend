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

package uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared

import play.api.data.Form
import play.api.data.Forms.*
import uk.gov.hmrc.securitiestransferchargefrontend.forms.mappings.Mappings
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.DetailsOfThisSharePurchase

import javax.inject.Inject

class DetailsOfThisSharePurchaseFormProvider @Inject() extends Mappings {

  private val maxNumOfShares = 999999999
  private val minNumOfShares = 1
  private val minNominalValue = BigDecimal("0.01")
  private val maxNominalValue = BigDecimal("999999999.99")

  def apply(affinityKey: String): Form[DetailsOfThisSharePurchase] =
    Form(
      mapping(
        "numberOfShares" -> int(
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.numberOfShares.required",
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.numberOfShares.wholeNumber",
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.numberOfShares.nonNumeric"
        ).verifying(s"${affinityKey}.sh03.detailsOfSharePurchase.error.numberOfShares.min",
          _ >= minNumOfShares
        ).verifying(s"${affinityKey}.sh03.detailsOfSharePurchase.error.numberOfShares.max",
          _ <= maxNumOfShares
        ),
        "typeOfShares" -> text(s"${affinityKey}.sh03.detailsOfSharePurchase.error.typeOfShares.required")
          .verifying(maxLength(100, s"${affinityKey}.sh03.detailsOfSharePurchase.error.typeOfShares.length")),
        "nominalValue" -> currency(
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.required",
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.invalidNumeric",
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.nonNumeric",
          s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.negative"
        ).verifying(
          firstError(
            minimumCurrency(minNominalValue, s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.belowMinimum"),
            maximumCurrency(maxNominalValue, s"${affinityKey}.sh03.detailsOfSharePurchase.error.nominalValue.aboveMaximum")
          )
        )
      )(DetailsOfThisSharePurchase.apply)(x => Some((x.numberOfShares, x.typeOfShares, x.nominalValue)))
    )
}
