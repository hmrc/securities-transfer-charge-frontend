/*
 * Copyright 2025 HM Revenue & Customs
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

package controllers.sh03.shared.bulk

import base.SpecBase
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import play.api.Application
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes.JourneyRecoveryController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.bulk.routes as sh03OrgBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{ParsedStcRowsRepository, SessionRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.InDays
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.sh03.shared.bulk.YourFileWillNotBeSavedViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.shared.bulk.YourFileWillNotBeSavedView

import java.time.temporal.ChronoUnit
import java.time.{Clock, Instant, ZoneOffset}
import scala.concurrent.Future

class YourFileWillNotBeSavedControllerSpec extends SpecBase with MockitoSugar {

  private lazy val pageRoute: String = routes.YourFileWillNotBeSavedController.onPageLoad().url
  private lazy val submitRoute: String = routes.YourFileWillNotBeSavedController.onSubmit().url

  private val fileReference = "file-ref"
  private val now           = Instant.parse("2026-11-19T10:00:00Z")
  private val fixedClock    = Clock.fixed(now, ZoneOffset.UTC)

  // Draft started 5 days ago, so 25 of the 30 days are left
  private val userAnswers: UserAnswers =
    emptyUserAnswers.copy(createdAt = now.minus(5, ChronoUnit.DAYS)).setFileUploadReference(fileReference)

  private def app(answers: Option[UserAnswers],
                  affinityGroup: AffinityGroup,
                  parsedStcRowsRepository: ParsedStcRowsRepository = mock[ParsedStcRowsRepository],
                  answerPersistenceService: AnswerPersistenceService = mock[AnswerPersistenceService],
                  sessionRepository: SessionRepository = mock[SessionRepository]): Application =
    applicationBuilder(userAnswers = answers, affinityGroup = affinityGroup, sessionRepository = sessionRepository)
      .overrides(
        bind[Clock].toInstance(fixedClock),
        bind[ParsedStcRowsRepository].toInstance(parsedStcRowsRepository),
        bind[AnswerPersistenceService].toInstance(answerPersistenceService)
      )
      .configure("microservice.services.securities-transfer-charge-save-and-return.draftTimeToLiveInDays" -> 30)
      .build()

  private def templateInstructionsFor(affinityGroup: AffinityGroup) =
    if affinityGroup == AffinityGroup.Agent then sh03AgentBulkRoutes.TemplateInstructionsController.onPageLoad()
    else sh03OrgBulkRoutes.TemplateInstructionsController.onPageLoad()

  "YourFileWillNotBeSavedController" - {

    "onPageLoad" - {

      Seq(
        (AffinityGroup.Organisation, () => sh03OrgBulkRoutes.CheckYourAnswersController.onPageLoad(fileReference)),
        (AffinityGroup.Agent, () => sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad())
      ).foreach { case (affinityGroup, checkYourAnswers) =>
        s"must send Continue my submission to check your answers for $affinityGroup" in {
          val application = app(Some(userAnswers), affinityGroup)

          running(application) {
            val request = FakeRequest(GET, pageRoute)
            val result  = route(application, request).value
            val view    = application.injector.instanceOf[YourFileWillNotBeSavedView]

            status(result) mustEqual OK
            contentAsString(result) mustEqual
              view(YourFileWillNotBeSavedViewModel(InDays(25), checkYourAnswers()))(request, messages(application)).toString
          }
        }
      }

      "must redirect to Journey Recovery for an organisation with no file reference" in {
        val application = app(Some(userAnswers.clearFileUploadReference()), AffinityGroup.Organisation)

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }

      "must not delete the file, save or clear anything" in {
        val parsedStcRowsRepository  = mock[ParsedStcRowsRepository]
        val answerPersistenceService = mock[AnswerPersistenceService]
        val sessionRepository        = mock[SessionRepository]
        val application = app(Some(userAnswers), AffinityGroup.Organisation, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

        running(application) {
          status(route(application, FakeRequest(GET, pageRoute)).value) mustEqual OK

          verify(parsedStcRowsRepository, never()).delete(any())
          verify(answerPersistenceService, never()).save(any())(any())
          verify(sessionRepository, never()).clear(any())
        }
      }

      "must redirect to Journey Recovery for an individual" in {
        val application = app(Some(userAnswers), AffinityGroup.Individual)

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to Journey Recovery if no existing data is found" in {
        val application = app(None, AffinityGroup.Organisation)

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }
    }

    "onSubmit" - {

      Seq(AffinityGroup.Organisation, AffinityGroup.Agent).foreach { affinityGroup =>
        s"must delete the file, save the draft without the file to resume at the template page, clear the session and redirect to the dashboard for $affinityGroup" in {
          val parsedStcRowsRepository = mock[ParsedStcRowsRepository]
          when(parsedStcRowsRepository.delete(any())).thenReturn(Future.unit)
          val answerPersistenceService = mock[AnswerPersistenceService]
          when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
          val sessionRepository = mock[SessionRepository]
          when(sessionRepository.clear(any())).thenReturn(Future.unit)

          val application = app(Some(userAnswers), affinityGroup, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

          running(application) {
            val result = route(application, FakeRequest(POST, submitRoute)).value

            status(result) mustEqual SEE_OTHER
            redirectLocation(result).value mustEqual dashboardRoutes.DashboardController.onPageLoad().url

            verify(parsedStcRowsRepository).delete(fileReference)

            val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
            verify(answerPersistenceService).save(captor.capture())(any[HeaderCarrier])
            captor.getValue.fileUploadReference mustBe None
            captor.getValue.data mustEqual userAnswers.data
            captor.getValue.nextPage mustBe Some(templateInstructionsFor(affinityGroup))

            verify(sessionRepository).clear(userAnswers.userId)
          }
        }
      }

      "must save the draft before deleting the file" in {
        val parsedStcRowsRepository = mock[ParsedStcRowsRepository]
        when(parsedStcRowsRepository.delete(any())).thenReturn(Future.unit)
        val answerPersistenceService = mock[AnswerPersistenceService]
        when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.clear(any())).thenReturn(Future.unit)

        val application = app(Some(userAnswers), AffinityGroup.Organisation, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

        running(application) {
          status(route(application, FakeRequest(POST, submitRoute)).value) mustEqual SEE_OTHER

          val order = org.mockito.Mockito.inOrder(answerPersistenceService, parsedStcRowsRepository)
          order.verify(answerPersistenceService).save(any[UserAnswers])(any[HeaderCarrier])
          order.verify(parsedStcRowsRepository).delete(fileReference)
        }
      }

      "must not delete the file or clear the session when saving the draft fails" in {
        val parsedStcRowsRepository = mock[ParsedStcRowsRepository]
        val answerPersistenceService = mock[AnswerPersistenceService]
        when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier]))
          .thenReturn(Future.failed(new RuntimeException("Failed to save UserAnswers. Status: 500")))
        val sessionRepository = mock[SessionRepository]

        val application = app(Some(userAnswers), AffinityGroup.Organisation, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

        running(application) {
          val result = route(application, FakeRequest(POST, submitRoute)).value

          an[RuntimeException] mustBe thrownBy(status(result))
          verify(parsedStcRowsRepository, never()).delete(any())
          verify(sessionRepository, never()).clear(any())
        }
      }

      "must not try to delete a file when there is no file reference" in {
        val parsedStcRowsRepository = mock[ParsedStcRowsRepository]
        val answerPersistenceService = mock[AnswerPersistenceService]
        when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.clear(any())).thenReturn(Future.unit)

        val application = app(Some(userAnswers.clearFileUploadReference()), AffinityGroup.Organisation, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

        running(application) {
          val result = route(application, FakeRequest(POST, submitRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual dashboardRoutes.DashboardController.onPageLoad().url
          verify(parsedStcRowsRepository, never()).delete(any())
        }
      }

      "must redirect to Journey Recovery for an individual without changing anything" in {
        val parsedStcRowsRepository  = mock[ParsedStcRowsRepository]
        val answerPersistenceService = mock[AnswerPersistenceService]
        val sessionRepository        = mock[SessionRepository]
        val application = app(Some(userAnswers), AffinityGroup.Individual, parsedStcRowsRepository, answerPersistenceService, sessionRepository)

        running(application) {
          val result = route(application, FakeRequest(POST, submitRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
          verify(parsedStcRowsRepository, never()).delete(any())
          verify(answerPersistenceService, never()).save(any())(any())
          verify(sessionRepository, never()).clear(any())
        }
      }

      "must redirect to Journey Recovery if no existing data is found" in {
        val application = app(None, AffinityGroup.Organisation)

        running(application) {
          val result = route(application, FakeRequest(POST, submitRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }
    }
  }
}
