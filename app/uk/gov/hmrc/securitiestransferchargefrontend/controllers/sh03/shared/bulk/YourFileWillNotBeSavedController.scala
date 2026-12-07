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
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.YourFileWillNotBeSavedController.{FromCheckYourAnswers, FromRole}
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.bulk.routes as sh03OrgBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.Mode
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

  // from is the page the user clicked Save and return on: FromRole or FromCheckYourAnswers
  def onPageLoad(from: String, mode: Mode): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) {
    implicit request =>
      cameFrom(from, mode) match {
        case Some(cameFrom) =>
          val deletion = DraftDeletion.from(request.userAnswers, clock, appConfig.draftTtlDays)
          Ok(view(YourFileWillNotBeSavedViewModel(deletion, cameFrom)))

        case None =>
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
          val draftWithResumePage = userAnswers.clearFileUploadReference().setNextPage(templateInstructionsPage)
          for {
            _ <- answerPersistenceService.save(draftWithResumePage)
            _ <- userAnswers.fileUploadReference.fold(Future.unit)(parsedStcRowsRepository.delete)
            _ <- sessionRepository.clear(userAnswers.userId)
          } yield Redirect(dashboardRoutes.DashboardController.onPageLoad())

        case None =>
          Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
      }
  }

  // The back link and Continue my submission go back to the page the user came from (the role page or CYA)
  private def cameFrom(from: String, mode: Mode)(implicit request: StcDataRequest[?]): Option[Call] =
    (request.request.affinityGroup, from) match {
      case (AffinityGroup.Organisation, FromRole)             => Some(sh03OrgBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(mode))
      case (AffinityGroup.Organisation, FromCheckYourAnswers) => Some(orgCheckYourAnswers)
      case (AffinityGroup.Agent, FromRole)                    => Some(sh03AgentBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(mode))
      case (AffinityGroup.Agent, FromCheckYourAnswers)        => Some(sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad())
      case _                                                  => None
    }

  // The org CYA page needs the file, so without one the user goes to upload it again
  private def orgCheckYourAnswers(implicit request: StcDataRequest[?]): Call =
    request.userAnswers.fileUploadReference.fold(sh03OrgBulkRoutes.TemplateInstructionsController.onPageLoad())(
      sh03OrgBulkRoutes.CheckYourAnswersController.onPageLoad
    )

  private def templateInstructions(implicit request: StcDataRequest[?]): Option[Call] =
    request.request.affinityGroup match {
      case AffinityGroup.Organisation => Some(sh03OrgBulkRoutes.TemplateInstructionsController.onPageLoad())
      case AffinityGroup.Agent        => Some(sh03AgentBulkRoutes.TemplateInstructionsController.onPageLoad())
      case _                          => None
    }
}

object YourFileWillNotBeSavedController {
  val FromRole: String             = "role"
  val FromCheckYourAnswers: String = "check-answers"
}
