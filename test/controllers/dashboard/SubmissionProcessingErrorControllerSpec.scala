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
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.FailedSubmission
import uk.gov.hmrc.securitiestransferchargefrontend.services.BulkStatusService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.SubmissionProcessingErrorViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.SubmissionProcessingErrorView

import scala.concurrent.Future

class SubmissionProcessingErrorControllerSpec extends SpecBase {

  private val failedId = SubmissionId("STT-100000001")
  private def pageRoute: String = routes.SubmissionProcessingErrorController.onPageLoad(failedId.value).url

  private def bulkStatusService(result: Option[FailedSubmission]): BulkStatusService = {
    val service = mock[BulkStatusService]
    when(service.getFailedSubmission(any[GroupIdentifier], any[SubmissionId])).thenAnswer { invocation =>
      val requested = invocation.getArgument[SubmissionId](1)
      Future.successful(if (requested == failedId) result else None)
    }
    service
  }

  "SubmissionProcessingErrorController" - {

    Seq(JourneyType.STF, JourneyType.SH03).foreach { journeyType =>

      s"must return OK and the ${journeyType.value} Total Failure page for a failed submission in the user's group" in {
        val failed      = FailedSubmission(failedId, journeyType, 4, 4, Some("upload.xlsx"))
        val application = applicationBuilder()
          .overrides(bind[BulkStatusService].toInstance(bulkStatusService(Some(failed))))
          .build()

        running(application) {
          val request = FakeRequest(GET, pageRoute)
          val result  = route(application, request).value
          val view    = application.injector.instanceOf[SubmissionProcessingErrorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(SubmissionProcessingErrorViewModel(failed))(request, messages(application)).toString
        }
      }
    }

    "must look the failure up for the signed-in user's group" in {
      val service     = bulkStatusService(None)
      val application = applicationBuilder().overrides(bind[BulkStatusService].toInstance(service)).build()

      running(application) {
        status(route(application, FakeRequest(GET, pageRoute)).value) mustEqual NOT_FOUND
        verify(service).getFailedSubmission(eqTo(base.Fixtures.testGroupIdentifier), eqTo(failedId))
      }
    }

    "must return NOT_FOUND when there is no failure for the submission in the user's group" in {
      val application = applicationBuilder()
        .overrides(bind[BulkStatusService].toInstance(bulkStatusService(None)))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, pageRoute)).value

        status(result) mustEqual NOT_FOUND
      }
    }
  }
}
