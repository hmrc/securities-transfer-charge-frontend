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

import base.SpecBase
import base.Fixtures.*
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.ProcessingStatus
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.PartiallyFailed
import uk.gov.hmrc.securitiestransferchargefrontend.services.{BulkStatusService, DashboardService}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.{PartialFailureBannerViewModel, SubmissionDetailsViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.SubmissionDetailsView

import java.time.{Clock, Instant, ZoneOffset}
import scala.concurrent.Future

class SubmissionDetailsControllerSpec extends SpecBase {

  "SubmissionDetails Controller" - {

    "must return OK and the correct view for a GET" in {

      val mockDashboardService = mock[DashboardService]

      when(mockDashboardService.getSubmission(any(), any())(any()))
        .thenReturn(Future.successful(singleSubmissionReadyToPay))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[DashboardService].toInstance(mockDashboardService))
        .build()


      running(application) {
        val request = FakeRequest(GET, routes.SubmissionDetailsController.onPageLoad(testSubmissionId.toString).url)

        val view = application.injector.instanceOf[SubmissionDetailsView]
        val viewModel: SubmissionDetailsViewModel =
          SubmissionDetailsViewModel.build(singleSubmissionReadyToPay)(messages(application))

        val result = route(application, request).value


        status(result) mustEqual OK
        contentAsString(result) mustEqual view(viewModel)(request, messages(application)).toString
      }
    }

    "the partial failure banner" - {

      val now        = Instant.parse("2026-11-06T09:00:00Z")
      val fixedClock = Clock.fixed(now, ZoneOffset.UTC)

      val partialFailure = ProcessingStatus(
        testGroupIdentifier, testSubmissionId, PartiallyFailed(Map(3 -> "001: invalid row", 4 -> "001: invalid row")),
        now.minusSeconds(5 * 24 * 60 * 60), Some("transfers.xlsx"), Some(30), Some(JourneyType.STF)
      )

      def pageFor(stored: Option[ProcessingStatus]) = pageWhenLookupReturns(Future.successful(stored), stored)

      def pageWhenLookupReturns(lookup: Future[Option[ProcessingStatus]], stored: Option[ProcessingStatus]) = {
        val mockDashboardService = mock[DashboardService]
        when(mockDashboardService.getSubmission(any(), any())(any())).thenReturn(Future.successful(singleSubmissionReadyToPay))
        val mockBulkStatusService = mock[BulkStatusService]
        when(mockBulkStatusService.getPartiallyFailed(any(), any())).thenReturn(lookup)

        val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            bind[DashboardService].toInstance(mockDashboardService),
            bind[BulkStatusService].toInstance(mockBulkStatusService),
            bind[Clock].toInstance(fixedClock)
          )
          .build()

        running(application) {
          val request = FakeRequest(GET, routes.SubmissionDetailsController.onPageLoad(testSubmissionId.toString).url)
          val result  = route(application, request).value
          val view    = application.injector.instanceOf[SubmissionDetailsView]
          val model   = SubmissionDetailsViewModel.build(singleSubmissionReadyToPay)(messages(application))
          val banner  = stored.flatMap(PartialFailureBannerViewModel.build(_, AffinityGroup.Individual, fixedClock, 30))
          val outcome = (status(result), contentAsString(result), view(model, banner)(request, messages(application)).toString)

          // Looks up the partial failure for this submission in the signed-in user's group
          verify(mockBulkStatusService).getPartiallyFailed(eqTo(base.Fixtures.testGroupIdentifier), eqTo(testSubmissionId))
          outcome
        }
      }

      "must be shown when some transfers in the submission failed" in {
        val (resultStatus, body, expected) = pageFor(Some(partialFailure))

        resultStatus mustEqual OK
        body mustEqual expected
      }

      "must not be shown once the partial failure is no longer stored" in {
        val (resultStatus, body, expected) = pageFor(None)

        resultStatus mustEqual OK
        body mustEqual expected
      }

      "must not be shown, and the submission details still shown, if the partial failure can't be looked up" in {
        val (resultStatus, body, expected) = pageWhenLookupReturns(Future.failed(new RuntimeException("mongo down")), None)

        resultStatus mustEqual OK
        body mustEqual expected
      }
    }
  }
}
