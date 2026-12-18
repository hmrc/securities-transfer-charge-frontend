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

package models

import base.SpecBase
import play.api.i18n.Lang
import uk.gov.hmrc.securitiestransferchargefrontend.models.SubmissionConfirmationState.*
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, SubmissionConfirmationViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.StcChargeSuccess
import uk.gov.hmrc.securitiestransferchargefrontend.services.SubmissionCreateResponseSuccess

import java.time.LocalDate

class SubmissionConfirmationViewModelSpec extends SpecBase {

  private given Lang = Lang("en")

  private def charge(chargeType: String, amount: BigDecimal) =
    StcChargeSuccess(1, "1234567890", "desc", "REF", chargeType, amount, "2026-06-23")

  private def response(tax: BigDecimal, penalties: BigDecimal) =
    val charges = Seq(charge("STT", tax), charge("LFP", penalties / 2), charge("LPI", penalties / 2))
    SubmissionCreateResponseSuccess(submissionId, "1234567890", Seq("REF"), tax + penalties,
      LocalDate.of(2026, 6, 23), None, charges, Some(LocalDate.of(2026, 6, 1)))

  "SubmissionConfirmationViewModel" - {
    "derives the state from tax and penalties" in {
      SubmissionConfirmationViewModel(response(10, 0))(JourneyType.STF, isBulk = false).state mustBe TaxDueNoPenalties
      SubmissionConfirmationViewModel(response(0, 0))(JourneyType.STF, isBulk = false).state mustBe NoTaxDueNoPenalties
      SubmissionConfirmationViewModel(response(10, 5))(JourneyType.STF, isBulk = false).state mustBe TaxDueAndPenalties
      SubmissionConfirmationViewModel(response(0, 5))(JourneyType.STF, isBulk = false).state mustBe NoTaxDuePenaltiesDue
    }
    "only exposes the transfer reference when no tax is due (state D)" in {
      SubmissionConfirmationViewModel(response(10, 0))(JourneyType.STF, isBulk = false).transferReference mustBe None
      SubmissionConfirmationViewModel(response(10, 5))(JourneyType.STF, isBulk = false).transferReference mustBe None
      SubmissionConfirmationViewModel(response(0, 5))(JourneyType.STF, isBulk = false).transferReference mustBe Some("1234567890")
    }
    "never exposes a transfer reference for a bulk submission" in {
      val vm = SubmissionConfirmationViewModel(response(0, 5))(JourneyType.STF, isBulk = true)
      vm.state mustBe NoTaxDuePenaltiesDue
      vm.transferReference mustBe None
      vm.isBulk mustBe true
    }
    "exposes the transfer reference in state D for SH03 single" in {
      val vm = SubmissionConfirmationViewModel(response(0, 5))(JourneyType.SH03, isBulk = false)
      vm.transferReference mustBe Some("1234567890")
      vm.wording mustBe ".sh03"
    }
    "never exposes a transfer reference for an SH03 bulk submission" in {
      val vm = SubmissionConfirmationViewModel(response(0, 5))(JourneyType.SH03, isBulk = true)
      vm.transferReference mustBe None
      vm.wording mustBe ".sh03.bulk"
    }
    "shows whole pound totals without decimals, and pence with two" in {
      SubmissionConfirmationViewModel(response(100, 0))(JourneyType.STF, isBulk = false).totalToPay mustBe "£100"
      SubmissionConfirmationViewModel(response(1000.10, 0))(JourneyType.STF, isBulk = false).totalToPay mustBe "£1,000.10"
      SubmissionConfirmationViewModel(response(0, 105.50))(JourneyType.STF, isBulk = false).totalToPay mustBe "£105.50"
    }
    "formats the total and dates" in {
      val vm = SubmissionConfirmationViewModel(response(10, 0.10))(JourneyType.STF, isBulk = false)
      vm.totalToPay mustBe "£10.10"
      vm.paymentDueBy mustBe "23 June 2026"
      vm.submissionDate mustBe "1 June 2026"
    }
  }
}
