/*
 * Copyright 2024 HM Revenue & Customs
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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers

import uk.gov.hmrc.securitiestransferchargefrontend.utils.DateTimeFormats
import uk.gov.hmrc.securitiestransferchargefrontend.config.CurrencyFormatter
import play.api.i18n.{I18nSupport, Lang, Messages}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.{StcAuthEnrolledAction, StcDataRequiredAction, StcDataRetrievalAction}
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.{ConfirmationViewModel, JourneyType, StfConfirmationState, StfConfirmationViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.BulkConfirmationDetails
import uk.gov.hmrc.securitiestransferchargefrontend.pages.BulkConfirmationDetailsPage
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{SessionRepository, TransactionResponseRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.shared.ConfirmationView
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.stf.shared.StfConfirmationView

import javax.inject.{Inject, Named}
import scala.concurrent.{ExecutionContext, Future}

class ConfirmationController @Inject()(
                                        val controllerComponents: MessagesControllerComponents,
                                        @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
                                        getData: StcDataRetrievalAction,
                                        requireData: StcDataRequiredAction,
                                        sessionRepository: SessionRepository,
                                        transactionResponseRepository: TransactionResponseRepository,
                                        view: ConfirmationView,
                                        stfView: StfConfirmationView
                                      )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  // STF (single and bulk) and SH03 single have their own page: states A, C and D at /submission-confirmation, and state B
  // (nothing to pay) at /submission-processed. SH03 bulk keeps the original page.
  def onPageLoad(): Action[AnyContent] = confirmation(processedPage = false)

  def onSubmissionProcessed(): Action[AnyContent] = confirmation(processedPage = true)

  private def confirmation(processedPage: Boolean): Action[AnyContent] =
    (stcAuthEnrolled andThen getData andThen requireData).async { implicit request =>
      val userAnswers = request.userAnswers
      val isBulk      = userAnswers.get(BulkConfirmationDetailsPage).isDefined

      // STF (single and bulk) and SH03 single use the new page. SH03 bulk keeps the original page for now.
      if userAnswers.journeyType == JourneyType.STF || !isBulk then stf(processedPage, isBulk)
      else if processedPage then Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
      else legacy
    }

  private def stf(processedPage: Boolean, isBulk: Boolean)(implicit request: StcDataRequest[AnyContent]): Future[Result] = {
    implicit val lang: Lang = messagesApi.preferred(request).lang
    val userAnswers = request.userAnswers

    transactionResponseRepository.retrieve(userAnswers.submissionId).map { response =>
      val viewModel   = StfConfirmationViewModel(response)(userAnswers.journeyType, isBulk)
      val isProcessed = viewModel.state == StfConfirmationState.NoTaxDueNoPenalties

      // The session is only cleared when the page is shown, so the redirect below still has the user answers.
      if isProcessed == processedPage then
        sessionRepository.clear(userAnswers.userId)
        Ok(stfView(viewModel))
      else if isProcessed then Redirect(routes.ConfirmationController.onSubmissionProcessed())
      else Redirect(routes.ConfirmationController.onPageLoad())
    }.recoverWith {
      // A bulk submission is stored once ETMP has responded. Until the processing page waits for that, the
      // response may not be there yet, so the original confirmation page is shown instead.
      case _: NoSuchElementException if isBulk && !processedPage => legacy
      case _: NoSuchElementException                             => Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
    }
  }

  private def legacy(implicit request: StcDataRequest[AnyContent]): Future[Result] = {
    implicit val messages: Messages = messagesApi.preferred(request)
    implicit val lang: Lang = messages.lang

    val isAgent = request.request.affinityGroupKey.contains("agent")
    val userAnswers = request.userAnswers

    sessionRepository.clear(request.userAnswers.userId)

    userAnswers.get(BulkConfirmationDetailsPage) match {
      case Some(details) =>
        Future.successful(Ok(view(ConfirmationViewModel(
          submissionId = details.submissionId.value,
          paymentDueBy = DateTimeFormats.formatDate(details.paymentDueBy),
          reference = details.agentReference,
          taxDue = CurrencyFormatter.currencyFormat(details.taxDue),
          isAgent = isAgent,
          journeyType = userAnswers.journeyType,
          isBulk = true
        ))))

      case None =>
        transactionResponseRepository.retrieve(userAnswers.submissionId).map { responseDetails =>
          val viewModel = ConfirmationViewModel(
            submissionId = userAnswers.submissionId.value,
            paymentDueBy = DateTimeFormats.formatDate(responseDetails.paymentDueBy),
            reference = responseDetails.agentReference,
            taxDue = CurrencyFormatter.currencyFormat(responseDetails.taxDue),
            isAgent = isAgent,
            journeyType = userAnswers.journeyType,
            isBulk = false
          )

          Ok(view(viewModel))
        }.recover {
          case _: NoSuchElementException =>
            Redirect(routes.JourneyRecoveryController.onPageLoad())
        }
    }
  }
}
