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

package viewmodels.dashboard

import base.{Fixtures, SpecBase}
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.i18n.{Messages, MessagesApi}
import uk.gov.hmrc.govukfrontend.views.viewmodels.content.Text
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.{EtmpChargeDetail, SttTransfer}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PaidChargesViewModel

import java.time.LocalDate

class PaidChargesViewModelSpec extends SpecBase with GuiceOneAppPerSuite {

  implicit private val messages: Messages = app.injector.instanceOf[MessagesApi].preferred(fakeRequest)

  private val utrn = Fixtures.testUtrn
  private val subId = Fixtures.testSubmissionId.toString

  private def charge(chargeType: String, amount: BigDecimal, pending: BigDecimal): EtmpChargeDetail =
    EtmpChargeDetail(
      utrn = utrn,
      chargeTypeDescription = chargeType,
      chargeReference = s"${chargeType}1",
      chargeType = chargeType,
      chargeAmountTotal = amount,
      chargeDueDate = LocalDate.now().minusDays(10),
      chargeAmountPending = pending
    )

  private def transferWith(charges: EtmpChargeDetail*): SttTransfer =
    Fixtures.readyToPaySttTransferTaxOnly.copy(charges = charges)

  private def rowText(viewModel: PaidChargesViewModel): Seq[(String, String)] =
    viewModel.chargesTable.rows.map { row =>
      def text(i: Int) = row(i).content match {
        case Text(value) => value
        case other       => fail(s"Unexpected content $other")
      }
      text(0) -> text(1)
    }

  "PaidChargesViewModel" - {

    "must have the charge type and amount paid column headers" in {
      val viewModel = PaidChargesViewModel.build(subId, 1, transferWith(charge("STT", 100, 0)))
      viewModel.chargesTable.head.value.map(_.content) mustBe Seq(
        Text(messages("paidCharges.table.chargeType")),
        Text(messages("paidCharges.table.amountPaid"))
      )
    }

    "must list every paid charge in the design order with GBP amounts" in {
      val transfer = transferWith(
        charge("LFP", BigDecimal("4332.20"), 0),
        charge("LPI", BigDecimal("0.05"), 0),
        charge("STT", 100, 0),
        charge("LPP", BigDecimal("10.10"), 0)
      )

      rowText(PaidChargesViewModel.build(subId, 1, transfer)) mustBe Seq(
        messages("transferDetails.charges.tax")                 -> "£100",
        messages("transferDetails.charges.latePaymentPenalty")  -> "£10.10",
        messages("transferDetails.charges.latePaymentInterest") -> "£0.05",
        messages("transferDetails.charges.lateFilingPenalty")   -> "£4,332.20"
      )
    }

    "must not list unpaid or part-paid charges" in {
      val transfer = transferWith(
        charge("STT", 150, 0),
        charge("LPP", BigDecimal("72.50"), BigDecimal("72.50")),
        charge("LPI", 20, 5),
        charge("LFP", 10, 0)
      )

      rowText(PaidChargesViewModel.build(subId, 2, transfer)) mustBe Seq(
        messages("transferDetails.charges.tax")               -> "£150",
        messages("transferDetails.charges.lateFilingPenalty") -> "£10"
      )
    }

    "must link back to the transfer" in {
      val viewModel = PaidChargesViewModel.build(subId, 3, transferWith(charge("STT", 100, 0)))
      viewModel.transferNumber mustBe 3
      viewModel.transferUrl mustBe dashboardRoutes.TransferDetailsController.onPageLoad(subId, 3).url
    }

    "paidCharges must be empty when nothing has been paid" in {
      PaidChargesViewModel.paidCharges(transferWith(charge("STT", 100, 100))) mustBe empty
    }
  }
}
