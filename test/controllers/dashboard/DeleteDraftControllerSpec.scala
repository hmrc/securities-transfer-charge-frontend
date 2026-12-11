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
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.UpstreamErrorResponse
import uk.gov.hmrc.securitiestransferchargefrontend.clients.SaveAndReturnClient
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.FlashKeys
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.SH03
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.DeleteDraftView

import java.time.Instant
import scala.concurrent.Future

class DeleteDraftControllerSpec extends SpecBase {

  private val draftAnswers = testUserAnswers.copy(journeyType = SH03, createdAt = Instant.parse("2026-11-01T09:00:00Z"))

  private val otherGroupsDraft = draftAnswers.copy(userId = UserId("another-user"), groupIdentifier = GroupIdentifier("another-group"))
  private val sameGroupOtherUsersDraft = draftAnswers.copy(userId = UserId("another-user"))

  private val userIdOnly = "microservice.save-and-return-uses-user-id-only"

  private val draftNotFound = UpstreamErrorResponse("draft not found", NOT_FOUND)

  private def processingStatusRepository(result: Future[Unit] = Future.unit): ProcessingStatusRepository = {
    val repository = mock[ProcessingStatusRepository]
    when(repository.delete(any[SubmissionId])).thenReturn(result)
    repository
  }

  "Delete Draft Controller" - {

    "onPageLoad" - {

      "must return OK and the delete draft view without deleting the draft" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(draftAnswers))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient).build()

        running(application) {
          val request = FakeRequest(GET, routes.DeleteDraftController.onPageLoad(testSubmissionId.value).url)

          val view = application.injector.instanceOf[DeleteDraftView]

          val result = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(testSubmissionId.value)(request, messages(application)).toString
          verify(mockSaveAndReturnClient, never()).deleteDraft(any())(any())
        }
      }

      "must return NOT_FOUND when the draft has been deleted or has expired" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(any())(any()))
          .thenReturn(Future.failed(draftNotFound))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient).build()

        running(application) {
          val request = FakeRequest(GET, routes.DeleteDraftController.onPageLoad(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual NOT_FOUND
        }
      }

      "must return NOT_FOUND when the draft belongs to another group" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(otherGroupsDraft))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient).build()

        running(application) {
          val request = FakeRequest(GET, routes.DeleteDraftController.onPageLoad(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual NOT_FOUND
        }
      }
      "must return NOT_FOUND for another user's draft in the same group when drafts are per user" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(sameGroupOtherUsersDraft))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient)
          .configure(userIdOnly -> true)
          .build()

        running(application) {
          val request = FakeRequest(GET, routes.DeleteDraftController.onPageLoad(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual NOT_FOUND
        }
      }
    }

    "onSubmit" - {

      Seq(
        "an individual" -> AffinityGroup.Individual,
        "an organisation" -> AffinityGroup.Organisation,
        "an agent" -> AffinityGroup.Agent
      ).foreach { case (userType, affinityGroup) =>

        s"must delete the draft and redirect to the submissions page with the deleted submission ID in the flash for $userType" in {

          val mockSaveAndReturnClient = mock[SaveAndReturnClient]

          when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
            .thenReturn(Future.successful(draftAnswers))
          when(mockSaveAndReturnClient.deleteDraft(eqTo(testSubmissionId))(any()))
            .thenReturn(Future.unit)

          val mockProcessingStatusRepository = processingStatusRepository()

          val application = applicationBuilder(
            saveAndReturnClient = mockSaveAndReturnClient,
            affinityGroup = affinityGroup
          ).overrides(bind[ProcessingStatusRepository].toInstance(mockProcessingStatusRepository)).build()

          running(application) {
            val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

            val result = route(application, request).value

            status(result) mustEqual SEE_OTHER
            redirectLocation(result).value mustEqual routes.SubmissionsController.onPageLoad().url
            flash(result).get(FlashKeys.DeletedDraftSubmissionId).value mustEqual testSubmissionId.value
            verify(mockSaveAndReturnClient).deleteDraft(eqTo(testSubmissionId))(any())
            verify(mockProcessingStatusRepository).delete(eqTo(testSubmissionId))
          }
        }
      }

      "must fail and not set the flash when the draft cannot be deleted" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(draftAnswers))
        when(mockSaveAndReturnClient.deleteDraft(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.failed(UpstreamErrorResponse("delete failed", INTERNAL_SERVER_ERROR)))

        val mockProcessingStatusRepository = processingStatusRepository()

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient)
          .overrides(bind[ProcessingStatusRepository].toInstance(mockProcessingStatusRepository))
          .build()

        running(application) {
          val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

          val result = route(application, request).value

          result.failed.futureValue mustBe an[UpstreamErrorResponse]
          verify(mockProcessingStatusRepository, never()).delete(any[SubmissionId])
        }
      }

      "must still redirect with the flash set when the processing status cannot be deleted" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(draftAnswers))
        when(mockSaveAndReturnClient.deleteDraft(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.unit)

        val mockProcessingStatusRepository = processingStatusRepository(Future.failed(new RuntimeException("mongo down")))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient)
          .overrides(bind[ProcessingStatusRepository].toInstance(mockProcessingStatusRepository))
          .build()

        running(application) {
          val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.SubmissionsController.onPageLoad().url
          flash(result).get(FlashKeys.DeletedDraftSubmissionId).value mustEqual testSubmissionId.value
          verify(mockProcessingStatusRepository).delete(eqTo(testSubmissionId))
        }
      }

      "must redirect to the submissions page with the flash set, without deleting, when the draft has already been deleted (e.g. a double-click)" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(any())(any()))
          .thenReturn(Future.failed(draftNotFound))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient).build()

        running(application) {
          val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.SubmissionsController.onPageLoad().url
          flash(result).get(FlashKeys.DeletedDraftSubmissionId).value mustEqual testSubmissionId.value
          verify(mockSaveAndReturnClient, never()).deleteDraft(any())(any())
        }
      }

      "must return NOT_FOUND and not delete a draft that belongs to another group" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(otherGroupsDraft))

        val mockProcessingStatusRepository = processingStatusRepository()

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient)
          .overrides(bind[ProcessingStatusRepository].toInstance(mockProcessingStatusRepository))
          .build()

        running(application) {
          val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual NOT_FOUND
          verify(mockSaveAndReturnClient, never()).deleteDraft(any())(any())
          verify(mockProcessingStatusRepository, never()).delete(any[SubmissionId])
        }
      }

      "must return NOT_FOUND and not delete another user's draft when drafts are per user" in {

        val mockSaveAndReturnClient = mock[SaveAndReturnClient]

        when(mockSaveAndReturnClient.retrieve(eqTo(testSubmissionId))(any()))
          .thenReturn(Future.successful(sameGroupOtherUsersDraft))

        val application = applicationBuilder(saveAndReturnClient = mockSaveAndReturnClient)
          .configure(userIdOnly -> true)
          .build()

        running(application) {
          val request = FakeRequest(POST, routes.DeleteDraftController.onSubmit(testSubmissionId.value).url)

          val result = route(application, request).value

          status(result) mustEqual NOT_FOUND
          verify(mockSaveAndReturnClient, never()).deleteDraft(any())(any())
        }
      }
    }
  }
}
