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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk

import com.google.inject.Inject
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes as sh03SharedBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.isReturn
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.ValidatedStcRow
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.BulkConfirmationDetails
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.sh03.Sh03BulkAnswersValidator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.BulkConfirmationDetailsPage
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers.callFormat
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.{BulkCheckYourAnswersPage, FileNotSavedReturnPage}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.BulkAgentReferencePage
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ParsedStcRowsRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.TransactionSubmissionService
import uk.gov.hmrc.securitiestransferchargefrontend.services.sh03.agents.bulk.CheckYourAnswersService
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.agents.bulk.CheckYourAnswersView
import uk.gov.hmrc.securitiestransferchargefrontend.services.{AnswerPersistenceService, ReliefsService}

import javax.inject.Named
import scala.concurrent.{ExecutionContext, Future}


class CheckYourAnswersController @Inject()(
                                            override val messagesApi: MessagesApi,
                                            @Named("agentsSh03") navigator: Navigator,
                                            @Named("agents") stcAuthEnrolled: StcAuthEnrolledAction,
                                            getData: StcDataRetrievalAction,
                                            requireData: StcDataRequiredAction,
                                            val controllerComponents: MessagesControllerComponents,
                                            view: CheckYourAnswersView,
                                            parsedStcRowsRepository: ParsedStcRowsRepository,
                                            checkYourAnswersService: CheckYourAnswersService,
                                            reliefsService: ReliefsService,
                                            transactionSubmissionService: TransactionSubmissionService,
                                            answerPersistenceService: AnswerPersistenceService
                                          )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {
  
  lazy val backLinkCall: Mode => UserAnswers => Call = mode => userAnswers => navigator.previousPage(BulkCheckYourAnswersPage, mode, userAnswers)
  
  def onPageLoad(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>
      Sh03BulkAnswersValidator.agents.missingAnswer(request.userAnswers) match {
        case Some(missingAnswerPage) =>
          Future.successful(Redirect(missingAnswerPage))

        case None =>
          val fileUploadRef = request.userAnswers.getFileUploadReference()
          reliefsService.getReliefs().flatMap { reliefs =>
        parsedStcRowsRepository.findDocumentByReference(fileUploadRef).map {
            case Some(doc) =>
              val viewModel = checkYourAnswersService.buildViewModel(request.userAnswers, doc, reliefs)
              Ok(view(viewModel, backLinkCall(NormalMode)(request.userAnswers)))

            case _ =>
              Redirect(routes.JourneyRecoveryController.onPageLoad())
          }
      }
      }
  }

  def onSubmit(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>
      if isReturn(request) then
        for {
          updatedAnswers <- Future.fromTry(request.userAnswers.set(FileNotSavedReturnPage, sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad()))
          _              <- answerPersistenceService.save(updatedAnswers)
        } yield Redirect(sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad())
      else {
        val fileUploadRef = request.userAnswers.getFileUploadReference()

        reliefsService.getReliefs().flatMap { reliefs =>
        parsedStcRowsRepository.findDocumentByReference(fileUploadRef).flatMap {
          case Some(doc) =>
            val rows = doc.rows.map(ValidatedStcRow.withNoErrors)

            val details = BulkConfirmationDetails(
              submissionId = request.userAnswers.submissionId,
              paymentDueBy = checkYourAnswersService.paymentDueBy(doc),
              taxDue = checkYourAnswersService.totalTaxDue(doc, reliefs),
              agentReference = request.userAnswers.get(BulkAgentReferencePage).flatMap(_.agentReference)
            )

            for {
              answers <- Future.fromTry(request.userAnswers.set(BulkConfirmationDetailsPage, details))
              nextPage <- navigator.nextPage(BulkCheckYourAnswersPage, NormalMode, answers, isReturn(request))
              _ = transactionSubmissionService.submitBulkSh03(rows)
            } yield Redirect(nextPage)

          case None => Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
        }
      }
      }
  }
}
