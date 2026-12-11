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

package controllers.dashboard

import base.Fixtures.{drafts, overdue, readyToPay}
import base.SpecBase
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import play.api.i18n.Messages
import play.api.inject
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.FlashKeys
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubscriptionId, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.pagination.PaginationModel
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.SubmissionSummary
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.FailedSubmission
import uk.gov.hmrc.securitiestransferchargefrontend.services.{BulkStatusService, DashboardService}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.SubmissionsViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.SubmissionsView

import scala.concurrent.Future

class SubmissionsControllerSpec extends SpecBase with MockitoSugar {

  lazy val submissionsRoute: String = routes.SubmissionsController.onPageLoad().url

  val mockDashboardService: DashboardService = mock[DashboardService]
  val recent: Seq[SubmissionSummary] = drafts ++ overdue ++ overdue

  private def mockServiceCalls(): Unit = {
    when(mockDashboardService.getDrafts(any[UserId], any[GroupIdentifier])(any[HeaderCarrier]))
      .thenReturn(Future.successful(drafts))

    when(mockDashboardService.getOverdue(any[SubscriptionId])(any[HeaderCarrier]))
      .thenReturn(Future.successful(overdue))

    when(mockDashboardService.getReadyToPay(any[SubscriptionId])(any[HeaderCarrier]))
      .thenReturn(Future.successful(readyToPay))

    when(mockDashboardService.getRecent(any[UserId], any[GroupIdentifier], any[SubscriptionId])(any[HeaderCarrier]))
      .thenReturn(Future.successful(recent))
  }


  "SubmissionsController" - {

    "must return OK and the correct view" in {

      mockServiceCalls()

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(inject.bind[DashboardService].toInstance(mockDashboardService))
          .build()

      running(application) {

        val request = FakeRequest(GET, submissionsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[SubmissionsView]

        implicit val msgs: Messages = messages(application)

        val submissionsViewModel = SubmissionsViewModel.build(
          allDrafts = drafts,
          allReadyToPay = readyToPay,
          allOverdue = overdue,
          allRecent = recent,
          paginationModel = PaginationModel.forSubmissions(
            totalDrafts = drafts.size,
            totalReadyToPay = readyToPay.size,
            totalOverdue = overdue.size,
            totalRecent = recent.size
          )
        )

        status(result) mustEqual OK

        contentAsString(result) mustEqual view(submissionsViewModel)(request, messages(application)).toString
      }
    }

    "must show the draft deleted banner when the flash contains a deleted draft ID" in {

      mockServiceCalls()

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(inject.bind[DashboardService].toInstance(mockDashboardService))
          .build()

      running(application) {

        val request = FakeRequest(GET, submissionsRoute)
          .withFlash(FlashKeys.DeletedDraftSubmissionId -> "STT-554345789")

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must include("Draft submission STT-554345789 has been deleted.")
      }
    }

    "must not show the draft deleted banner when the flash is empty" in {

      mockServiceCalls()

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(inject.bind[DashboardService].toInstance(mockDashboardService))
          .build()

      running(application) {

        val request = FakeRequest(GET, submissionsRoute)

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must not include "has been deleted"
      }
    }

    "must show the failed submissions banner for the user's group" in {

      mockServiceCalls()

      val mockBulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.getFailedSubmissions(any[GroupIdentifier]))
        .thenReturn(Future.successful(Seq(FailedSubmission(SubmissionId("STT-100000001"), JourneyType.STF, failedTransfers = 5, totalTransfers = 5))))

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            inject.bind[DashboardService].toInstance(mockDashboardService),
            inject.bind[BulkStatusService].toInstance(mockBulkStatusService)
          )
          .build()

      running(application) {

        val result = route(application, FakeRequest(GET, submissionsRoute)).value

        status(result) mustEqual OK
        contentAsString(result) must include("Your submission did not process correctly")
        contentAsString(result) must include("5 of 5 transfers need submitting again")
        org.mockito.Mockito.verify(mockBulkStatusService).getFailedSubmissions(base.Fixtures.testGroupIdentifier)
      }
    }

    "must link View to the Total Failure page only for SH03 failures" in {

      val sh03Failed = SubmissionSummary("STT-SH03-FAILED", None, None, uk.gov.hmrc.securitiestransferchargefrontend.models.search.SubmissionStatus.Draft, java.time.LocalDate.parse("2026-12-01"))
      val stfFailed  = sh03Failed.copy(submissionId = "STT-STF-FAILED")

      when(mockDashboardService.getDrafts(any[UserId], any[GroupIdentifier])(any[HeaderCarrier])).thenReturn(Future.successful(Seq(sh03Failed, stfFailed)))
      when(mockDashboardService.getOverdue(any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq.empty))
      when(mockDashboardService.getReadyToPay(any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq.empty))
      when(mockDashboardService.getRecent(any[UserId], any[GroupIdentifier], any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq(sh03Failed, stfFailed)))

      val mockBulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.getFailedSubmissions(any[GroupIdentifier])).thenReturn(Future.successful(Seq(
        FailedSubmission(SubmissionId("STT-SH03-FAILED"), JourneyType.SH03, failedTransfers = 2, totalTransfers = 2),
        FailedSubmission(SubmissionId("STT-STF-FAILED"), JourneyType.STF, failedTransfers = 2, totalTransfers = 2)
      )))

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            inject.bind[DashboardService].toInstance(mockDashboardService),
            inject.bind[BulkStatusService].toInstance(mockBulkStatusService)
          )
          .build()

      running(application) {
        val result = route(application, FakeRequest(GET, submissionsRoute)).value
        val body   = contentAsString(result)
        val viewLinks = org.jsoup.Jsoup.parse(body).select("table a.govuk-link").eachAttr("href")

        status(result) mustEqual OK
        viewLinks must contain(routes.SubmissionProcessingErrorController.onPageLoad("STT-SH03-FAILED").url)
        viewLinks must contain(routes.DraftController.onPageLoad("STT-STF-FAILED").url)
        viewLinks must not contain routes.SubmissionProcessingErrorController.onPageLoad("STT-STF-FAILED").url
      }
    }

    "must show a partial failure in the table with its submitted status, linked to its submission details" in {

      val sh03Partial = SubmissionSummary("STT-SH03-PARTIAL", Some("2027-01-02"), None, uk.gov.hmrc.securitiestransferchargefrontend.models.search.SubmissionStatus.ReadyToPay, java.time.LocalDate.parse("2026-12-01"))

      when(mockDashboardService.getDrafts(any[UserId], any[GroupIdentifier])(any[HeaderCarrier])).thenReturn(Future.successful(Seq.empty))
      when(mockDashboardService.getOverdue(any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq.empty))
      when(mockDashboardService.getReadyToPay(any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq(sh03Partial)))
      when(mockDashboardService.getRecent(any[UserId], any[GroupIdentifier], any[SubscriptionId])(any[HeaderCarrier])).thenReturn(Future.successful(Seq(sh03Partial)))

      val mockBulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.getFailedSubmissions(any[GroupIdentifier])).thenReturn(Future.successful(Seq(
        FailedSubmission(SubmissionId("STT-SH03-PARTIAL"), JourneyType.SH03, failedTransfers = 1, totalTransfers = 3, isPartialFailure = true)
      )))

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            inject.bind[DashboardService].toInstance(mockDashboardService),
            inject.bind[BulkStatusService].toInstance(mockBulkStatusService)
          )
          .build()

      running(application) {
        val result = route(application, FakeRequest(GET, submissionsRoute)).value
        val body   = contentAsString(result)
        val viewLinks = org.jsoup.Jsoup.parse(body).select("table a.govuk-link").eachAttr("href")

        status(result) mustEqual OK
        body must include("1 of 3 transfers need submitting again")
        body must not include "Not submitted"
        viewLinks must contain(routes.SubmissionDetailsController.onPageLoad("STT-SH03-PARTIAL").url)
        viewLinks must not contain routes.DraftController.onPageLoad("STT-SH03-PARTIAL").url
        viewLinks must not contain routes.SubmissionProcessingErrorController.onPageLoad("STT-SH03-PARTIAL").url
      }
    }
  }
}
