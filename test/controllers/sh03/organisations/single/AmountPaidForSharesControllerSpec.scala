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

package controllers.sh03.organisations.single

import base.SpecBase
import play.api.mvc.{Call, Request}
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.saveAndReturnButtonName
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Mode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.Page

import scala.concurrent.Future
import org.scalatestplus.mockito.MockitoSugar
import play.api.data.Form
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.single.routes as singleRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.AmountPaidForSharesFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, NormalMode}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.AmountPaidForSharesPage
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.organisations.single.AmountPaidForSharesView

class AmountPaidForSharesControllerSpec extends SpecBase with MockitoSugar {

  val formProvider = new AmountPaidForSharesFormProvider()
  val form: Form[BigDecimal] = formProvider(affinityKey = affinityGroupKeyOrg)

  val validAnswer: BigDecimal = BigDecimal("600.50")

  lazy val amountPaidForSharesRoute: String = singleRoutes.AmountPaidForSharesController.onPageLoad(NormalMode).url
  lazy val amountPaidForSharesRouteCheckMode: String = singleRoutes.AmountPaidForSharesController.onPageLoad(CheckMode).url

  "AmountPaidForShares Controller" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(GET, amountPaidForSharesRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AmountPaidForSharesView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must return OK and the correct view for a GET in CheckMode" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(GET, amountPaidForSharesRouteCheckMode)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AmountPaidForSharesView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form, CheckMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = emptyUserAnswers.set(AmountPaidForSharesPage, validAnswer).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(GET, amountPaidForSharesRoute)

        val view = application.injector.instanceOf[AmountPaidForSharesView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form.fill(validAnswer), NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(POST, amountPaidForSharesRoute).withFormUrlEncodedBody(("value", validAnswer.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual testNextPage.url
      }
    }

    "must save the answer and pass isReturn to the navigator when Save and return to dashboard is selected" in {

      var captured: Option[(UserAnswers, Boolean)] = None

      val recordingNavigator: Navigator = new Navigator {
        private val base = getNavigator
        override def nextPage(page: Page, mode: Mode, userAnswers: UserAnswers, isReturn: Boolean = false)(implicit request: Request[_]): Future[Call] = {
          captured = Some((userAnswers, isReturn))
          Future.successful(testNextPage)
        }
        override def returnToDashboard(userAnswers: UserAnswers): Future[Call] = base.returnToDashboard(userAnswers)
        override def previousPage(page: Page, mode: Mode, userAnswers: UserAnswers): Call = testBackLinkRoute
        override def previousPage(page: Page, mode: Mode, userAnswers: Option[UserAnswers]): Call = testBackLinkRoute
        override def errorPage(forPage: Page): Call = testErrorPage
        override val userAnswersValidator = base.userAnswersValidator
      }

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(recordingNavigator))
        .build()

      running(application) {
        val request = FakeRequest(POST, amountPaidForSharesRoute)
          .withFormUrlEncodedBody(("value", validAnswer.toString), (saveAndReturnButtonName, ""))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        captured.value._2 mustBe true
        captured.value._1.get(AmountPaidForSharesPage).value mustEqual validAnswer
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[Navigator].qualifiedWith("orgSh03").toInstance(getNavigator))
        .build()

      running(application) {
        val request = FakeRequest(POST, amountPaidForSharesRoute).withFormUrlEncodedBody(("value", "invalid value"))

        val boundForm = form.bind(Map("value" -> "invalid value"))

        val view = application.injector.instanceOf[AmountPaidForSharesView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual
          view(boundForm, NormalMode, testBackLinkRoute)(request, messages(application)).toString
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, amountPaidForSharesRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(POST, amountPaidForSharesRoute).withFormUrlEncodedBody(("value", validAnswer.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}
