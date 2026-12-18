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

package uk.gov.hmrc.securitiestransferchargefrontend.models

import play.api.i18n.Lang
import uk.gov.hmrc.securitiestransferchargefrontend.config.CurrencyFormatter
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.EtmpSuccessResponseExtensions.ChargeType
import java.time.LocalDate
import uk.gov.hmrc.securitiestransferchargefrontend.services.SubmissionCreateResponseSuccess
import uk.gov.hmrc.securitiestransferchargefrontend.utils.DateTimeFormats

enum SubmissionConfirmationState:
  case TaxDueNoPenalties        // A
  case NoTaxDueNoPenalties      // B
  case TaxDueAndPenalties       // C
  case NoTaxDuePenaltiesDue     // D

object SubmissionConfirmationState:
  def from(taxDue: Boolean, penaltiesDue: Boolean): SubmissionConfirmationState =
    (taxDue, penaltiesDue) match
      case (true, false)  => TaxDueNoPenalties
      case (false, false) => NoTaxDueNoPenalties
      case (true, true)   => TaxDueAndPenalties
      case (false, true)  => NoTaxDuePenaltiesDue

final case class SubmissionConfirmationViewModel(
  state: SubmissionConfirmationState,
  submissionId: String,
  totalToPay: String,
  paymentDueBy: String,
  transferReference: Option[String],
  submissionDate: String,
  journeyType: JourneyType,
  isBulk: Boolean
) {
  // Picks the wording: single or bulk share buyback (SH03), bulk STF, or single STF (no suffix).
  val wording: String = (journeyType, isBulk) match {
    case (JourneyType.SH03, true) => ".sh03.bulk"
    case (JourneyType.SH03, _)    => ".sh03"
    case (_, true)                => ".bulk"
    case _                        => ""
  }
}

object SubmissionConfirmationViewModel:

  // Late filing and late payment penalties, and late payment interest. Any other charge is tax.
  private val penaltyChargeTypes = Set(ChargeType.lateFiling, ChargeType.latePayment, ChargeType.latePaymentInterest)

  def stateFor(response: SubmissionCreateResponseSuccess): SubmissionConfirmationState =
    val (penalties, tax) = response.charges.partition(c => penaltyChargeTypes.contains(c.chargeType))
    SubmissionConfirmationState.from(
      taxDue       = tax.map(_.chargeAmount).sum > 0,
      penaltiesDue = penalties.map(_.chargeAmount).sum > 0
    )

  def apply(response: SubmissionCreateResponseSuccess)(journeyType: JourneyType, isBulk: Boolean)(using Lang): SubmissionConfirmationViewModel =
    val state = stateFor(response)
    SubmissionConfirmationViewModel(
      state             = state,
      submissionId      = response.submissionId.value,
      totalToPay        = CurrencyFormatter.currencyFormat(response.taxDue),
      paymentDueBy      = DateTimeFormats.formatDate(response.paymentDueBy),
      // The transfer reference is only issued once there is no tax charge left to pay. A bulk submission has
      // a reference for each transfer, so none is shown on this page.
      transferReference = Option.when(!isBulk && state == SubmissionConfirmationState.NoTaxDuePenaltiesDue)(response.utrn),
      submissionDate    = DateTimeFormats.formatDate(response.submissionDate.getOrElse(LocalDate.now(DateTimeFormats.ukZoneId))),
      journeyType       = journeyType,
      isBulk            = isBulk
    )
