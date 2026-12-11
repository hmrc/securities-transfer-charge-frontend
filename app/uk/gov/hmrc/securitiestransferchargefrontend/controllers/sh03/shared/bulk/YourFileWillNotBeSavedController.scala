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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk

import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents}
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.bulk.routes as sh03OrgBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{ParsedStcRowsRepository, SessionRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.sh03.shared.bulk.YourFileWillNotBeSavedViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.shared.bulk.YourFileWillNotBeSavedView

import java.time.Clock
import javax.inject.{Inject, Named}
import scala.concurrent.{ExecutionContext, Future}

class YourFileWillNotBeSavedController @Inject()(
                                                  override val messagesApi: MessagesApi,
                                                  @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
                                                  getData: StcDataRetrievalAction,
                                                  requireData: StcDataRequiredAction,
                                                  val controllerComponents: MessagesControllerComponents,
                                                  view: YourFileWillNotBeSavedView,
                                                  parsedStcRowsRepository: ParsedStcRowsRepository,
                                                  answerPersistenceService: AnswerPersistenceService,
                                                  sessionRepository: SessionRepository,
                                                  appConfig: FrontendAppConfig,
                                                  clock: Clock
                                                )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  def onPageLoad(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) {
    implicit request =>
      // Continue my submission goes to check your answers, which sends the user to any missing answer.
      // The back link uses the browser history, so it goes to the page the user clicked Save and return on.
      (templateInstructions, checkYourAnswers) match {
        case (Some(_), Some(continueCall)) =>
          val deletion = DraftDeletion.from(request.userAnswers, clock, appConfig.draftTtlDays)
          Ok(view(YourFileWillNotBeSavedViewModel(deletion, continueCall)))

        case _ =>
          Redirect(routes.JourneyRecoveryController.onPageLoad())
      }
  }

  // Return to dashboard: the uploaded file is dropped, the rest of the answers are kept as a draft.
  def onSubmit(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>
      templateInstructions match {
        case Some(templateInstructionsPage) =>
          val userAnswers = request.userAnswers
          // Without the file the draft resumes at the template page, so the user uploads it again
          for {
            _     <- answerPersistenceService.save(userAnswers.clearFileUploadReference().setNextPage(templateInstructionsPage))
            _     <- userAnswers.fileUploadReference.fold(Future.unit)(parsedStcRowsRepository.delete)
            _     <- sessionRepository.clear(userAnswers.userId)
          } yield Redirect(dashboardRoutes.DashboardController.onPageLoad())

        case None =>
          Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
      }
  }

  private def checkYourAnswers(implicit request: StcDataRequest[?]): Option[Call] =
    request.request.affinityGroup match {
      case AffinityGroup.Organisation => request.userAnswers.fileUploadReference.map(sh03OrgBulkRoutes.CheckYourAnswersController.onPageLoad)
      case AffinityGroup.Agent        => Some(sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad())
      case _                          => None
    }

  private def templateInstructions(implicit request: StcDataRequest[?]): Option[Call] =
    request.request.affinityGroup match {
      case AffinityGroup.Organisation => Some(sh03OrgBulkRoutes.TemplateInstructionsController.onPageLoad())
      case AffinityGroup.Agent        => Some(sh03AgentBulkRoutes.TemplateInstructionsController.onPageLoad())
      case _                          => None
    }
}
