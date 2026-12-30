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

package controllers

import base.SpecBase
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import org.scalatest.BeforeAndAfterEach
import org.scalatestplus.mockito.MockitoSugar
import play.api.i18n.{Lang, Messages}
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, SubmissionConfirmationViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{BulkConfirmationDetails, StcChargeSuccess}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.BulkConfirmationDetailsPage
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.TransactionResponseRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.SubmissionCreateResponseSuccess
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.shared.SubmissionConfirmationView

import java.time.LocalDate
import scala.concurrent.Future

class ConfirmationControllerSpec extends SpecBase with MockitoSugar with BeforeAndAfterEach {

  private val mockTransactionResponseRepository = mock[TransactionResponseRepository]

  "ConfirmationController" - {

    "must return OK and the correct view when transaction response exists" in {
      val paymentDueBy = LocalDate.of(2024, 12, 31)
      val taxDue = BigDecimal("1000.50")
      val responseSuccess = SubmissionCreateResponseSuccess(
        submissionId = submissionId,
        utrn = testUtrn, 
        chargeReferences = Seq("CHARGE-REF-001"),
        taxDue = taxDue,
        paymentDueBy = paymentDueBy,
        agentReference = None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "CHARGE-REF-001", "STT", taxDue, "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1))
      )

      when(mockTransactionResponseRepository.retrieve(any()))
        .thenReturn(Future.successful(responseSuccess))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(
          bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository)
        )
        .build()

      running(application) {
        implicit val msgs: Messages = messages(application)
        implicit val lang: Lang = msgs.lang

        val request = FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)
        val view = application.injector.instanceOf[SubmissionConfirmationView]
        val result = route(application, request).value

        val viewModel = SubmissionConfirmationViewModel(responseSuccess)(JourneyType.STF, isBulk = false)

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(viewModel)(request, messages(application)).toString
      }
    }

    "must show the STF confirmation page for a bulk submission using the stored response" in {
      val response = SubmissionCreateResponseSuccess(
        submissionId, testUtrn, Seq("REF"), BigDecimal(10), LocalDate.of(2024, 12, 31), None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "REF", "STT", BigDecimal(10), "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1)))
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.successful(response))

      val details = BulkConfirmationDetails(submissionId, LocalDate.of(2024, 12, 31), BigDecimal(10), None)
      val answers = emptyUserAnswers.set(BulkConfirmationDetailsPage, details).success.value
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)).value
        status(result) mustEqual OK
        contentAsString(result) must include("Transfer reference numbers: Not issued yet")
      }
    }

    "must show the new confirmation page for an SH03 bulk submission" in {
      val response = SubmissionCreateResponseSuccess(
        submissionId, testUtrn, Seq("REF"), BigDecimal(10), LocalDate.of(2024, 12, 31), None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "REF", "STT", BigDecimal(10), "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1)))
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.successful(response))

      val details = BulkConfirmationDetails(submissionId, LocalDate.of(2024, 12, 31), BigDecimal(10), None)
      val answers = emptyUserAnswers.copy(journeyType = JourneyType.SH03).set(BulkConfirmationDetailsPage, details).success.value
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)).value
        status(result) mustEqual OK
        contentAsString(result) must (include("Transfer reference numbers: Not issued yet") and include("each share purchase"))
      }
    }

    "must fall back to the original confirmation page for a bulk submission with no stored response yet" in {
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.failed(new NoSuchElementException("Not found")))

      val details = BulkConfirmationDetails(submissionId, LocalDate.of(2024, 12, 31), BigDecimal(10), None)
      val answers = emptyUserAnswers.set(BulkConfirmationDetailsPage, details).success.value
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)).value
        status(result) mustEqual OK
        contentAsString(result) must include("Submission confirmation")
      }
    }

    "must show the new confirmation page for an SH03 single submission" in {
      val response = SubmissionCreateResponseSuccess(
        submissionId, testUtrn, Seq("REF"), BigDecimal(10), LocalDate.of(2024, 12, 31), None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "REF", "STT", BigDecimal(10), "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1)))
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.successful(response))

      val answers = emptyUserAnswers.copy(journeyType = JourneyType.SH03)
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)).value
        status(result) mustEqual OK
        contentAsString(result) must (include("Total to pay") and include("share purchase"))
      }
    }

    "must redirect to /submission-processed when nothing is due" in {
      val response = SubmissionCreateResponseSuccess(
        submissionId, testUtrn, Seq("REF"), BigDecimal(0), LocalDate.of(2024, 12, 31), None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "REF", "STT", BigDecimal(0), "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1)))
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.successful(response))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.ConfirmationController.onSubmissionProcessed().url

        val processed = route(application, FakeRequest(GET, routes.ConfirmationController.onSubmissionProcessed().url)).value
        status(processed) mustEqual OK
        contentAsString(processed) must include("Submission processed")
      }
    }

    "must redirect /submission-processed to /submission-confirmation when something is due" in {
      val response = SubmissionCreateResponseSuccess(
        submissionId, testUtrn, Seq("REF"), BigDecimal(10), LocalDate.of(2024, 12, 31), None,
        charges = Seq(StcChargeSuccess(1, testUtrn, "desc", "REF", "STT", BigDecimal(10), "2024-12-31")),
        submissionDate = Some(LocalDate.of(2024, 12, 1)))
      when(mockTransactionResponseRepository.retrieve(any())).thenReturn(Future.successful(response))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.ConfirmationController.onSubmissionProcessed().url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.ConfirmationController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery when transaction response does not exist" in {
      when(mockTransactionResponseRepository.retrieve(any()))
        .thenReturn(Future.failed(new NoSuchElementException("Not found")))

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(
          bind[TransactionResponseRepository].toInstance(mockTransactionResponseRepository)
        )
        .build()

      running(application) {
        val request = FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value must include("there-is-a-problem")
      }
    }

    "must redirect to Journey Recovery if there are no user answers" in {
      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, routes.ConfirmationController.onPageLoad().url)
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}
