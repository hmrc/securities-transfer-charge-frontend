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

package views.shared

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import uk.gov.hmrc.securitiestransferchargefrontend.models.SubmissionConfirmationState.*
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, SubmissionConfirmationState, SubmissionConfirmationViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.shared.SubmissionConfirmationView
import views.ViewBaseSpec

class SubmissionConfirmationViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application = applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[SubmissionConfirmationView]

  private def model(state: SubmissionConfirmationState, utrn: Option[String] = None, isBulk: Boolean = false, journeyType: JourneyType = JourneyType.STF) =
    SubmissionConfirmationViewModel(state, "STT-55434578", "£10.10", "23 June 2026", utrn, "1 June 2026", journeyType, isBulk)

  private def render(vm: SubmissionConfirmationViewModel): Document =
    Jsoup.parse(viewInstance(vm)(fakeRequest, messages).body)

  "SubmissionConfirmationView" - {

    "state A" - {
      val doc = render(model(TaxDueNoPenalties))
      val text = doc.select("main").text()

      "shows total, due date, submission id and 'Not issued yet'" in {
        doc.select("h1").text() mustBe "Total to pay: £10.10"
        text must include("Payment due by: 23 June 2026")
        text must include("Submission ID: STT-55434578")
        text must include("Transfer reference number: Not issued yet")
      }
      "does not show the penalties line" in {
        text must not include "This amount includes"
      }
      "shows the payment details inside the blue box" in {
        doc.select(".stc-payment-panel h1").text() mustBe "Total to pay: £10.10"
        doc.select(".stc-payment-panel #continue-to-payment").size mustBe 1
        doc.select(".stc-payment-panel #view-submission").size mustBe 1
      }
      "has the payment button and view submission link" in {
        doc.select("#continue-to-payment").text() mustBe "Continue to payment"
        doc.select("#view-submission").attr("href") must include("STT-55434578")
      }
    }

    "state B" - {
      val doc = render(model(NoTaxDueNoPenalties))
      "shows the processed panel, submission details and dashboard link" in {
        doc.select(".govuk-panel__title").text() mustBe "Submission processed"
        doc.select(".govuk-panel__body").text() mustBe "Your securities transfer confirmation is available to view"
        doc.select(".govuk-summary-list").text() must (include("STT-55434578") and include("1 June 2026"))
        doc.select("#return-to-dashboard").text() mustBe "Return to dashboard"
        doc.select("#view-transfer-confirmation").text() mustBe "View your securities transfer confirmation"
      }
      "does not use the blue box" in {
        doc.select(".stc-payment-panel").size mustBe 0
      }
      "has no payment button" in {
        doc.select("#continue-to-payment").size mustBe 0
      }
    }

    "state C" - {
      val text = render(model(TaxDueAndPenalties)).select("main").text()
      "shows the includes line, due date and 'Not issued yet'" in {
        text must include("This amount includes the tax due, as well as any penalties and interest.")
        text must include("Payment due by: 23 June 2026")
        text must include("Transfer reference number: Not issued yet")
      }
    }

    "state D" - {
      val text = render(model(NoTaxDuePenaltiesDue, Some("1234567890"))).select("main").text()
      "shows the transfer reference and no due date" in {
        text must include("This amount includes penalties and interest.")
        text must include("Transfer reference number: 1234567890")
        text must not include "Payment due by"
        text must not include "Not issued yet"
      }
    }
  }

    "bulk" - {
      "state A uses the plural transfer reference wording" in {
        val text = render(model(TaxDueNoPenalties, isBulk = true)).select("main").text()
        text must include("Transfer reference numbers: Not issued yet")
        text must include("transfer reference numbers will be issued for each transfer, for example 1234567890.")
        text must include("containing details of each transfer, and use it to confirm they have been reported to HMRC and the tax paid.")
      }
      "state C says penalties and interest without 'any'" in {
        val text = render(model(TaxDueAndPenalties, isBulk = true)).select("main").text()
        text must include("This amount includes the tax due, as well as penalties and interest.")
        text must not include "as well as any penalties"
        text must include("Transfer reference numbers: Not issued yet")
      }
      "state D has no transfer reference line" in {
        val text = render(model(NoTaxDuePenaltiesDue, isBulk = true)).select("main").text()
        text must include("This amount includes penalties and interest.")
        text must include("confirm the transfers have been reported to HMRC.")
        text must not include "Transfer reference"
        text must not include "Payment due by"
      }
      "state B refers to the transfers" in {
        val doc = render(model(NoTaxDueNoPenalties, isBulk = true))
        doc.select("main").text() must include("and use it to confirm the transfers have been reported to HMRC.")
        doc.title must include("Securities Transfer (STF)")
      }
    }

    "SH03 single" - {
      def sh03(state: SubmissionConfirmationState, utrn: Option[String] = None) =
        render(model(state, utrn, journeyType = JourneyType.SH03))

      "uses the share buyback title" in {
        sh03(TaxDueNoPenalties).title must include("Share buyback (SH03)")
      }
      "state A talks about the share purchase" in {
        val text = sh03(TaxDueNoPenalties).select("main").text()
        text must include("Transfer reference number: Not issued yet")
        text must include("a transfer reference number will be issued for the share purchase, for example 1234567890.")
        text must include("containing details of your share purchase, and use it to confirm the share purchase has been reported to HMRC and the tax paid.")
      }
      "state B talks about the share purchase" in {
        sh03(NoTaxDueNoPenalties).select("main").text() must include("and use it to confirm the share purchase has been reported to HMRC.")
      }
      "state C keeps the 'any penalties' wording" in {
        val text = sh03(TaxDueAndPenalties).select("main").text()
        text must include("This amount includes the tax due, as well as any penalties and interest.")
        text must include("Transfer reference number: Not issued yet")
      }
      "state D shows the transfer reference and the share purchase wording" in {
        val text = sh03(NoTaxDuePenaltiesDue, Some("1234567890")).select("main").text()
        text must include("Transfer reference number: 1234567890")
        text must include("confirm the share purchase has been reported to HMRC.")
        text must not include "Payment due by"
      }
  
    "SH03 bulk" - {
      def sh03Bulk(state: SubmissionConfirmationState) =
        render(model(state, isBulk = true, journeyType = JourneyType.SH03))

      "uses the share buyback title" in {
        sh03Bulk(TaxDueNoPenalties).title must include("Share buyback (SH03)")
      }
      "state A talks about each share purchase" in {
        val text = sh03Bulk(TaxDueNoPenalties).select("main").text()
        text must include("Transfer reference numbers: Not issued yet")
        text must include("transfer reference numbers will be issued for each share purchase, for example 1234567890.")
        text must include("containing details of each share purchase, and use it to confirm they have been reported to HMRC and the tax paid.")
      }
      "state B talks about the share purchases" in {
        sh03Bulk(NoTaxDueNoPenalties).select("main").text() must include("and use it to confirm the share purchases have been reported to HMRC.")
      }
      "state C says penalties and interest without 'any'" in {
        val text = sh03Bulk(TaxDueAndPenalties).select("main").text()
        text must include("This amount includes the tax due, as well as penalties and interest.")
        text must not include "as well as any penalties"
        text must include("Transfer reference numbers: Not issued yet")
      }
      "state D has no transfer reference line" in {
        val text = sh03Bulk(NoTaxDuePenaltiesDue).select("main").text()
        text must include("This amount includes penalties and interest.")
        text must include("confirm the share purchases have been reported to HMRC.")
        text must not include "Transfer reference"
        text must not include "Payment due by"
      }
    }
  }
}
