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

package uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard

import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.Aliases.{HeadCell, TableRow}
import uk.gov.hmrc.govukfrontend.views.viewmodels.content.Text
import uk.gov.hmrc.govukfrontend.views.viewmodels.table.Table
import uk.gov.hmrc.securitiestransferchargefrontend.config.CurrencyFormatter
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.EtmpSuccessResponseExtensions.*
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.{EtmpChargeDetail, SttTransfer}

/**
 * Everything the Paid charges page needs.
 *
 * @param chargesTable the fully paid charges of one transfer; unpaid and part-paid charges stay on the Transfer details page
 */
final case class PaidChargesViewModel(
  submissionId     : String,
  transferNumber   : Int,
  transferUrl      : String,
  chargesTable     : Table
)

object PaidChargesViewModel {

  private val chargeKinds: Seq[(String, EtmpChargeDetail => Boolean)] = Seq(
    "tax"                 -> (_.isTaxCharge),
    "latePaymentPenalty"  -> (_.isLatePaymentPenalty),
    "latePaymentInterest" -> (_.isLatePaymentInterest),
    "lateFilingPenalty"   -> (_.isLateFilingPenalty)
  )

  def paidCharges(transfer: SttTransfer): Seq[(String, EtmpChargeDetail)] =
    for {
      (key, matches) <- chargeKinds
      charge         <- transfer.charges.filter(c => matches(c) && c.isPaid)
    } yield key -> charge

  def build(submissionId: String, transferNumber: Int, transfer: SttTransfer)(implicit messages: Messages): PaidChargesViewModel = {
    val rows = paidCharges(transfer).map { case (key, charge) =>
      Seq(
        TableRow(content = Text(messages(s"transferDetails.charges.$key"))),
        TableRow(content = Text(CurrencyFormatter.currencyFormat(charge.chargeAmountTotal)), format = Some("numeric"))
      )
    }

    PaidChargesViewModel(
      submissionId   = submissionId,
      transferNumber = transferNumber,
      transferUrl    = dashboardRoutes.TransferDetailsController.onPageLoad(submissionId, transferNumber).url,
      chargesTable   = Table(
        head = Some(Seq(
          HeadCell(content = Text(messages("paidCharges.table.chargeType"))),
          HeadCell(content = Text(messages("paidCharges.table.amountPaid")), format = Some("numeric"))
        )),
        rows = rows
      )
    )
  }
}
