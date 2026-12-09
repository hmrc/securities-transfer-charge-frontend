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

package controllers.sh03.organisations.bulk

import base.SpecBase
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import play.api.data.Form
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes.JourneyRecoveryController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.bulk.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes as sh03SharedBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.saveAndReturnButtonName
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.RoleAtPurchasingCompanyFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.RoleAtPurchasingCompany
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers.callFormat
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.{BulkRoleAtPurchasingCompanyPage, FileNotSavedReturnPage}
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.SessionRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.organisations.bulk.RoleAtPurchasingCompanyView

import scala.concurrent.Future

class RoleAtPurchasingCompanyControllerSpec extends SpecBase with MockitoSugar {

  lazy val roleAtPurchasingCompanyRoute: String = routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode, None).url

  val formProvider = new RoleAtPurchasingCompanyFormProvider()
  val form: Form[RoleAtPurchasingCompany] = formProvider(affinityGroupKeyOrg)

  val validData: RoleAtPurchasingCompany = RoleAtPurchasingCompany("director", None)
  val validUkSocietasData: RoleAtPurchasingCompany = RoleAtPurchasingCompany("ukSocietas", Some("Management Board"))

  val testReference = "test-ref"

  "RoleAtPurchasingCompany Controller" - {

    "must return OK and the correct view for a GET when fileUploadReference is present in the query string" in {

      val mockAnswerPersistenceService = mock[AnswerPersistenceService]
      when(mockAnswerPersistenceService.save(any())(any())).thenReturn(Future.successful(()))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
        )
        .build()

      running(application) {
        val getRequestWithRef = routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode, Some(testReference)).url
        val request = FakeRequest(GET, getRequestWithRef)

        val result = route(application, request).value

        val view = application.injector.instanceOf[RoleAtPurchasingCompanyView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered (Standard Role)" in {

      val mockAnswerPersistenceService = mock[AnswerPersistenceService]
      when(mockAnswerPersistenceService.save(any())(any())).thenReturn(Future.successful(()))

      val userAnswers = emptyUserAnswers.set(BulkRoleAtPurchasingCompanyPage, validData).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
        )
        .build()

      running(application) {
        val getRequestWithRef = routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode, Some(testReference)).url
        val request = FakeRequest(GET, getRequestWithRef)

        val view = application.injector.instanceOf[RoleAtPurchasingCompanyView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form.fill(validData), NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered (UK Societas)" in {

      val mockAnswerPersistenceService = mock[AnswerPersistenceService]
      when(mockAnswerPersistenceService.save(any())(any())).thenReturn(Future.successful(()))

      val userAnswers = emptyUserAnswers.set(BulkRoleAtPurchasingCompanyPage, validUkSocietasData).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
        )
        .build()

      running(application) {
        val getRequestWithRef = routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode, Some(testReference)).url
        val request = FakeRequest(GET, getRequestWithRef)

        val view = application.injector.instanceOf[RoleAtPurchasingCompanyView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form.fill(validUkSocietasData), NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid standard data is submitted" in {

      val mockAnswerPersistenceService = mock[AnswerPersistenceService]
      when(mockAnswerPersistenceService.save(any())(any())).thenReturn(Future.successful(()))

      val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

      val application = applicationBuilder(userAnswers = Some(userAnswersWithRef))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
        )
        .build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "director"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual testNextPage.url
      }
    }

    "must redirect to the next page when valid UK Societas data is submitted" in {

      val mockAnswerPersistenceService = mock[AnswerPersistenceService]
      when(mockAnswerPersistenceService.save(any())(any())).thenReturn(Future.successful(()))

      val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

      val application = applicationBuilder(userAnswers = Some(userAnswersWithRef))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
        )
        .build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "ukSocietas"), ("uksOrgan", "Management Board"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual testNextPage.url
      }
    }

    "must save the role, keep the fileUploadReference and redirect to Your File Will Not Be Saved from the role page with Save and return to dashboard" in {

      val answerPersistenceService = mock[AnswerPersistenceService]
      when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
      val sessionRepository = mock[SessionRepository]

      val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

      val application = applicationBuilder(userAnswers = Some(userAnswersWithRef), sessionRepository = sessionRepository)
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(answerPersistenceService)
        )
        .build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "director"), (saveAndReturnButtonName, ""))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad().url

        val saved = savedAnswers(answerPersistenceService)
        saved.get(FileNotSavedReturnPage) mustBe Some(routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode))
        saved.get(BulkRoleAtPurchasingCompanyPage) mustBe Some(validData)
        saved.fileUploadReference mustBe Some(testReference)
        verify(sessionRepository, never()).clear(any())
      }
    }

    "must save the role page in check mode as the page to return to when Save and return is clicked in check mode" in {

      val answerPersistenceService = mock[AnswerPersistenceService]
      when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers.setFileUploadReference(testReference)))
        .overrides(
          bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
          bind[AnswerPersistenceService].toInstance(answerPersistenceService)
        )
        .build()

      running(application) {
        val request =
          FakeRequest(POST, routes.RoleAtPurchasingCompanyController.onSubmit(CheckMode).url)
            .withFormUrlEncodedBody(("role", "director"), (saveAndReturnButtonName, ""))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad().url
        savedAnswers(answerPersistenceService).get(FileNotSavedReturnPage) mustBe Some(routes.RoleAtPurchasingCompanyController.onPageLoad(CheckMode))
      }
    }

    "must return a Bad Request and errors when invalid data is submitted (missing role)" in {

      val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

      val application = applicationBuilder(userAnswers = Some(userAnswersWithRef))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", ""))

        val boundForm = form.bind(Map("role" -> ""))

        val view = application.injector.instanceOf[RoleAtPurchasingCompanyView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must return a Bad Request and errors when invalid data is submitted (UK Societas missing organ name)" in {

      val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

      val application = applicationBuilder(userAnswers = Some(userAnswersWithRef))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "ukSocietas"), ("uksOrgan", ""))

        val boundForm = form.bind(Map("role" -> "ukSocietas", "uksOrgan" -> ""))

        val view = application.injector.instanceOf[RoleAtPurchasingCompanyView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, roleAtPurchasingCompanyRoute)
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "director"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a GET if fileUploadReference is missing from both the query string and UserAnswers" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, roleAtPurchasingCompanyRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a POST if fileUploadReference is missing from UserAnswers" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, roleAtPurchasingCompanyRoute)
            .withFormUrlEncodedBody(("role", "director"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "when an unsupported role is submitted" - {

      val unsupportedRoleData = RoleAtPurchasingCompany(RoleAtPurchasingCompany.unsupportedRole, None)

      "must remove the role and redirect to the cannot submit page with Save and continue" in {

        val mockAnswerPersistenceService = mock[AnswerPersistenceService]
        when(mockAnswerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
        val mockSessionRepository = mock[SessionRepository]
        val mockNavigator = mock[Navigator]

        val userAnswers = emptyUserAnswers
          .set(BulkRoleAtPurchasingCompanyPage, unsupportedRoleData).success.value
          .setFileUploadReference(testReference)

        val application = applicationBuilder(userAnswers = Some(userAnswers), sessionRepository = mockSessionRepository)
          .overrides(
            bind[Navigator].qualifiedWith("orgSh03").toInstance(mockNavigator),
            bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
          )
          .build()

        running(application) {
          val request =
            FakeRequest(POST, roleAtPurchasingCompanyRoute)
              .withFormUrlEncodedBody(("role", RoleAtPurchasingCompany.unsupportedRole))

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.CannotSubmitFormErrorController.onPageLoad().url

          val saved = savedAnswers(mockAnswerPersistenceService)
          saved.get(FileNotSavedReturnPage) mustBe None
          saved.get(BulkRoleAtPurchasingCompanyPage) mustBe None
          saved.fileUploadReference mustBe Some(testReference)
          saved.nextPage mustBe Some(routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode))
          verify(mockNavigator, never()).nextPage(any(), any(), any(), any())(any())
          verify(mockSessionRepository, never()).clear(any())
        }
      }

      "must remove the role, keep the fileUploadReference and redirect to Your File Will Not Be Saved with Save and return to dashboard" in {

        val mockAnswerPersistenceService = mock[AnswerPersistenceService]
        when(mockAnswerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
        val mockSessionRepository = mock[SessionRepository]

        val userAnswersWithRef = emptyUserAnswers.setFileUploadReference(testReference)

        val application = applicationBuilder(userAnswers = Some(userAnswersWithRef), sessionRepository = mockSessionRepository)
          .overrides(
            bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator),
            bind[AnswerPersistenceService].toInstance(mockAnswerPersistenceService)
          )
          .build()

        running(application) {
          val request =
            FakeRequest(POST, roleAtPurchasingCompanyRoute)
              .withFormUrlEncodedBody(("role", RoleAtPurchasingCompany.unsupportedRole), (saveAndReturnButtonName, ""))

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad().url

          val saved = savedAnswers(mockAnswerPersistenceService)
          saved.get(FileNotSavedReturnPage) mustBe Some(routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode))
          saved.get(BulkRoleAtPurchasingCompanyPage) mustBe None
          saved.fileUploadReference mustBe Some(testReference)
          saved.nextPage mustBe Some(routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode))
          verify(mockSessionRepository, never()).clear(any())
        }
      }
    }
  }

  private def savedAnswers(mockAnswerPersistenceService: AnswerPersistenceService): UserAnswers = {
    val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
    verify(mockAnswerPersistenceService).save(captor.capture())(any[HeaderCarrier])
    captor.getValue
  }
}