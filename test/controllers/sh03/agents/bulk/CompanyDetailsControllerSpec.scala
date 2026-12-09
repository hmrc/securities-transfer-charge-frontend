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

package controllers.sh03.agents.bulk

import base.SpecBase
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import play.api.data.Form
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes as sh03SharedBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.saveAndReturnButtonName
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.agents.bulk.CompanyDetailsFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.SH03
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers.callFormat
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.bulk.CompanyDetails
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.BulkCompanyDetailsPage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.FileNotSavedReturnPage
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.agents.bulk.CompanyDetailsView

import scala.concurrent.Future

class CompanyDetailsControllerSpec extends SpecBase with MockitoSugar {

  val formProvider = new CompanyDetailsFormProvider()
  val form: Form[CompanyDetails] = formProvider()

  lazy val companyDetailsRoute: String = sh03AgentBulkRoutes.CompanyDetailsController.onPageLoad(NormalMode).url

  val validAnswer: CompanyDetails = CompanyDetails("Test Company Ltd", "AB123456")

  "CompanyDetailsController" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(GET, companyDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[CompanyDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = UserAnswers(testUserId, testGroupIdentifier, submissionId,SH03)
        .set(BulkCompanyDetailsPage, validAnswer).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(GET, companyDetailsRoute)

        val view = application.injector.instanceOf[CompanyDetailsView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form.fill(validAnswer), NormalMode,testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must redirect to next page when valid data is submitted" in {
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(
              ("companyName", "Test Company Ltd"),
              ("companyRegistrationNumber", "AB123456")
            )

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual testNextPage.url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(("value", "invalid value"))

        val boundForm = form.bind(Map("value" -> "invalid value"))

        val view = application.injector.instanceOf[CompanyDetailsView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode,testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must return a Bad Request when company name is empty" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(
              ("companyName", ""),
              ("companyRegistrationNumber", "AB123456")
            )

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
      }
    }

    "must return a Bad Request when CRN is not 8 characters" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(
              ("companyName", "Test Company"),
              ("companyRegistrationNumber", "ABC123")
            )

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
      }
    }

    "must return a Bad Request when CRN contains invalid characters" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("agentsSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(
              ("companyName", "Test Company"),
              ("companyRegistrationNumber", "AB12-456")
            )

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, companyDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, companyDetailsRoute)
            .withFormUrlEncodedBody(
              ("companyName", "Test Company Ltd"),
              ("companyRegistrationNumber", "AB123456")
            )

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "on Save and return" - {

      val answersWithFile: UserAnswers = emptyUserAnswers.setFileUploadReference("file-ref")

      def saveAndReturn(answers: UserAnswers, mode: Mode, answerPersistenceService: AnswerPersistenceService, navigator: Navigator) = {
        val application = applicationBuilder(userAnswers = Some(answers), affinityGroup = AffinityGroup.Agent)
          .overrides(
            bind[Navigator].qualifiedWith("agentsSh03").toInstance(navigator),
            bind[AnswerPersistenceService].toInstance(answerPersistenceService)
          )
          .build()

        running(application) {
          val request = FakeRequest(POST, sh03AgentBulkRoutes.CompanyDetailsController.onSubmit(mode).url)
            .withFormUrlEncodedBody(("companyName", "Test Company Ltd"), ("companyRegistrationNumber", "AB123456"), (saveAndReturnButtonName, ""))
          val result = route(application, request).value
          (status(result), redirectLocation(result))
        }
      }

      "must save this page in check mode as the page to return to and redirect to Your File Will Not Be Saved" in {
        val answerPersistenceService = mock[AnswerPersistenceService]
        when(answerPersistenceService.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.unit)
        val navigator = mock[Navigator]

        val (resultStatus, location) = saveAndReturn(answersWithFile, CheckMode, answerPersistenceService, navigator)

        resultStatus mustEqual SEE_OTHER
        location.value mustEqual sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad().url

        val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(answerPersistenceService).save(captor.capture())(any[HeaderCarrier])
        captor.getValue.get(FileNotSavedReturnPage) mustBe Some(sh03AgentBulkRoutes.CompanyDetailsController.onPageLoad(CheckMode))
        captor.getValue.fileUploadReference mustBe Some("file-ref")
        verify(navigator, never()).nextPage(any(), any(), any(), any())(any())
      }

      "must return to the dashboard in normal mode, as the file has not been uploaded yet" in {
        val answerPersistenceService = mock[AnswerPersistenceService]

        val (resultStatus, location) = saveAndReturn(emptyUserAnswers, NormalMode, answerPersistenceService, getNavigator)

        resultStatus mustEqual SEE_OTHER
        location.value mustEqual testNextPage.url
        verify(answerPersistenceService, never()).save(any[UserAnswers])(any[HeaderCarrier])
      }
    }
  }
}
