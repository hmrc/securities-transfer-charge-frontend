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
import play.api.mvc.Call
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.routes as sh03AgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.routes as sh03OrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.BeforeYouStartController
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{ProcessingStatus, RowNumber}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.PartiallyFailed
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.{InDays, Today, Tomorrow, formatTime}

import java.time.Clock

// The Submission details banner for a bulk submission in which some transfers failed
final case class PartialFailureBannerViewModel(
  failedTransfers: Int,
  totalTransfers: Int,
  fileName: String,
  failedRows: Seq[RowNumber],
  newSubmission: Call,
  deletion: DraftDeletion
) {

  def summary(implicit messages: Messages): String =
    messages("submissionDetails.partialFailure.summary", PartialFailureBannerViewModel.inWords(failedTransfers).capitalize, totalTransfers, fileName)

  def affectedRows(implicit messages: Messages): String =
    messages("submissionDetails.partialFailure.rows", PartialFailureBannerViewModel.rowRanges(failedRows))

  def disappears(implicit messages: Messages): String = deletion match {
    case InDays(days) => messages("submissionDetails.partialFailure.disappearsIn", days)
    case Tomorrow(at) => messages("submissionDetails.partialFailure.disappearsTomorrow", formatTime(at))
    case Today(at)    => messages("submissionDetails.partialFailure.disappearsToday", formatTime(at))
  }
}

object PartialFailureBannerViewModel {

  // Shows while the partial failure is stored. Records saved without the file name, number of rows or journey type get no banner.
  def build(status: ProcessingStatus, affinityGroup: AffinityGroup, clock: Clock, ttlDays: Int): Option[PartialFailureBannerViewModel] =
    for {
      rowFailures <- rowFailures(status)
      fileName    <- status.fileName
      total       <- status.numberOfRows
      journeyType <- status.journeyType
    } yield PartialFailureBannerViewModel(
      failedTransfers = rowFailures.size,
      totalTransfers  = total,
      fileName        = fileName,
      failedRows      = rowFailures.keys.toSeq,
      newSubmission   = newSubmissionFor(journeyType, affinityGroup),
      deletion        = DraftDeletion.from(status.uploadedAt, clock, ttlDays)
    )

  private def rowFailures(status: ProcessingStatus): Option[Map[RowNumber, String]] =
    status.status match {
      case PartiallyFailed(rowFailures) => Some(rowFailures)
      case _                            => None
    }

  // Create a new submission goes straight to How many transfers, as the user has done this submission before
  private def newSubmissionFor(journeyType: JourneyType, affinityGroup: AffinityGroup): Call =
    (journeyType, affinityGroup) match {
      case (JourneyType.STF, _)                           => BeforeYouStartController.nextPage(affinityGroup)
      case (JourneyType.SH03, AffinityGroup.Organisation) => sh03OrgRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
      case (JourneyType.SH03, AffinityGroup.Agent)        => sh03AgentRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
      case _                                              => routes.JourneyRecoveryController.onPageLoad()
    }

  /*
   * Rows separated by commas with "and" before the last. Three or more consecutive rows are grouped as "first to last";
   * a pair of consecutive rows is listed separately. For example 3, 6, 7, 12, 14 to 27, 36 and 54
   */
  def rowRanges(rows: Seq[RowNumber])(implicit messages: Messages): String = {
    val groups = rows.distinct.sorted.foldLeft(List.empty[(Int, Int)]) {
      case ((start, end) :: rest, row) if row == end + 1 => (start, row) :: rest
      case (acc, row)                                    => (row, row) :: acc
    }.reverse

    // Row numbers are passed as text, so messages doesn't add thousands separators (1003, not 1,003)
    val parts = groups.flatMap {
      case (start, end) if end - start < 2 => (start to end).map(_.toString)
      case (start, end)                    => Seq(messages("submissionDetails.partialFailure.rowRange", start.toString, end.toString))
    }

    parts match {
      case Nil           => ""
      case single :: Nil => single
      case _             => messages("submissionDetails.partialFailure.rowList", parts.init.mkString(", "), parts.last)
    }
  }

  private val units = Vector("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
    "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
  private val tens  = Vector("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

  // A number in words, for example 87 is "eighty-seven" and 123 is "one hundred and twenty-three".
  // A bulk file has at most 10,000 rows and a partial failure accepts at least one, so at most 9,999 fail.
  def inWords(n: Int): String = n match {
    case n if n < 20   => units(n)
    case n if n < 100  => tens(n / 10) + (if n % 10 == 0 then "" else "-" + units(n % 10))
    case n if n < 1000 => units(n / 100) + " hundred" + (if n % 100 == 0 then "" else " and " + inWords(n % 100))
    case n             => inWords(n / 1000) + " thousand" + remainder(n % 1000)
  }

  private def remainder(n: Int): String =
    if n == 0 then "" else if n < 100 then " and " + inWords(n) else " " + inWords(n)
}
