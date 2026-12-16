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

import base.SpecBase
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.i18n.{Messages, MessagesApi}
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.routes as sh03AgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.routes as sh03OrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.agents.routes as stfAgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.routes as stfIndividualRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.routes as stfOrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.ProcessingStatus
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.{Failed, PartiallyFailed}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.{InDays, Today, Tomorrow}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PartialFailureBannerViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PartialFailureBannerViewModel.{inWords, rowRanges}

import java.time.{Clock, Instant, LocalTime, ZoneOffset}

class PartialFailureBannerViewModelSpec extends SpecBase with GuiceOneAppPerSuite {

  implicit private val messages: Messages = app.injector.instanceOf[MessagesApi].preferred(fakeRequest)

  private val failedAt = Instant.parse("2026-11-01T09:00:00Z")
  private def clockAt(instant: String) = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)
  private val fiveDaysLater = clockAt("2026-11-06T09:00:00Z")

  private def status(journeyType: JourneyType, rows: Seq[Int], total: Int = 30) =
    ProcessingStatus(
      GroupIdentifier("group"), SubmissionId("STT-000000001"),
      PartiallyFailed(rows.map(_ -> "001: invalid row").toMap),
      failedAt, Some("transfers.xlsx"), Some(total), Some(journeyType)
    )

  "rowRanges" - {

    "must group consecutive rows and put 'and' before the last (AC2)" in {
      rowRanges(Seq(3, 6, 12) ++ (14 to 27) ++ Seq(36, 54)) mustBe "3, 6, 12, 14 to 27, 36 and 54"
    }

    "must sort the rows first" in {
      rowRanges(Seq(23, 1, 4, 2, 3, 5, 6)) mustBe "1 to 6 and 23"
    }

    "must show a single row on its own" in {
      rowRanges(Seq(7)) mustBe "7"
    }

    "must join two separate rows with 'and'" in {
      rowRanges(Seq(3, 9)) mustBe "3 and 9"
    }

    "must list a pair of consecutive rows separately, not as a range" in {
      rowRanges(Seq(3, 4, 9)) mustBe "3, 4 and 9"
      rowRanges(Seq(1, 2, 50, 99, 100)) mustBe "1, 2, 50, 99 and 100"
    }

    "must group three consecutive rows as a range" in {
      rowRanges(Seq(3, 4, 5, 9)) mustBe "3 to 5 and 9"
    }

    "must list a pair at the end separately after a range" in {
      rowRanges(Seq(4) ++ (11 to 14) ++ (17 to 20) ++ Seq(22, 23)) mustBe "4, 11 to 14, 17 to 20, 22 and 23"
    }

    "must show one range when every row is consecutive" in {
      rowRanges(5 to 10) mustBe "5 to 10"
    }

    "must show rows over 1,000 without thousands separators, in ranges and on their own" in {
      rowRanges(Seq(998) ++ (1003 to 1010) ++ Seq(1200, 9999)) mustBe "998, 1003 to 1010, 1200 and 9999"
    }
  }

  "inWords" - {
    Seq(
      1 -> "one", 4 -> "four", 15 -> "fifteen", 20 -> "twenty", 87 -> "eighty-seven", 100 -> "one hundred",
      123 -> "one hundred and twenty-three", 1000 -> "one thousand", 1005 -> "one thousand and five",
      2340 -> "two thousand three hundred and forty", 9999 -> "nine thousand nine hundred and ninety-nine"
    ).foreach { case (number, words) =>
      s"must write $number as '$words'" in {
        inWords(number) mustBe words
      }
    }
  }

  "build" - {

    "must build the banner for a partially failed submission (AC1)" in {
      val banner = PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3, 5, 9)), AffinityGroup.Organisation, fiveDaysLater, 30).value

      banner.summary mustBe "Three of 30 transfers in transfers.xlsx were not processed correctly. The rest have been submitted."
      banner.affectedRows mustBe "The affected rows are: 3, 5 and 9."
      banner.deletion mustBe InDays(25)
      banner.disappears mustBe "This message will automatically disappear in 25 days."
    }

    Seq(
      (JourneyType.STF, AffinityGroup.Individual, stfIndividualRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad(), "AC3"),
      (JourneyType.STF, AffinityGroup.Organisation, stfOrgRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad(), "AC3"),
      (JourneyType.STF, AffinityGroup.Agent, stfAgentRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad(), "AC3"),
      (JourneyType.SH03, AffinityGroup.Organisation, sh03OrgRoutes.HowToNotifyAboutShareBuybackController.onPageLoad(), "AC4"),
      (JourneyType.SH03, AffinityGroup.Agent, sh03AgentRoutes.HowToNotifyAboutShareBuybackController.onPageLoad(), "AC4")
    ).foreach { case (journeyType, affinityGroup, howManyTransfers, ac) =>
      s"must link an $affinityGroup $journeyType submission to its How many transfers page ($ac)" in {
        PartialFailureBannerViewModel.build(status(journeyType, Seq(3)), affinityGroup, fiveDaysLater, 30).value.newSubmission mustBe howManyTransfers
      }
    }

    "must say tomorrow at the time on the 29th day" in {
      val banner = PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)), AffinityGroup.Organisation, clockAt("2026-11-30T09:00:00Z"), 30).value

      banner.deletion mustBe Tomorrow(LocalTime.of(9, 0))
      banner.disappears mustBe "This message will automatically disappear tomorrow at 9:00am."
    }

    "must say today at the time on the 30th day" in {
      val banner = PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)), AffinityGroup.Organisation, clockAt("2026-12-01T08:00:00Z"), 30).value

      banner.deletion mustBe Today(LocalTime.of(9, 0))
      banner.disappears mustBe "This message will automatically disappear today at 9:00am."
    }

    "must not build a banner for a total failure" in {
      PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)).copy(status = Failed), AffinityGroup.Organisation, fiveDaysLater, 30) mustBe None
    }

    "must not build a banner if the file name, number of rows or journey type was not stored" in {
      PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)).copy(fileName = None), AffinityGroup.Organisation, fiveDaysLater, 30) mustBe None
      PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)).copy(numberOfRows = None), AffinityGroup.Organisation, fiveDaysLater, 30) mustBe None
      PartialFailureBannerViewModel.build(status(JourneyType.STF, Seq(3)).copy(journeyType = None), AffinityGroup.Organisation, fiveDaysLater, 30) mustBe None
    }
  }
}
