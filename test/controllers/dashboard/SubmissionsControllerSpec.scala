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
import base.stubs.StubBulkStatusService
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
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId, SubscriptionId, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.pagination.PaginationModel
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.SubmissionSummary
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
    "must show the important banner for submissions that partially failed" in {

      mockServiceCalls()

      val failed = Seq(FailedSubmission(SubmissionId("STT-123456789"), 15, 30))

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            inject.bind[DashboardService].toInstance(mockDashboardService),
            inject.bind[BulkStatusService].toInstance(new StubBulkStatusService(failed))
          )
          .build()

      running(application) {

        val request = FakeRequest(GET, submissionsRoute)

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must include("Your submission did not process correctly")
        contentAsString(result) must include("15 of 30 transfers need submitting again")
      }
    }

    "must not show the important banner when no submissions have partially failed" in {

      mockServiceCalls()

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            inject.bind[DashboardService].toInstance(mockDashboardService),
            inject.bind[BulkStatusService].toInstance(new StubBulkStatusService())
          )
          .build()

      running(application) {

        val request = FakeRequest(GET, submissionsRoute)

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must not include "did not process correctly"
      }
    }
  }
}
