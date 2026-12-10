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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard

import play.api.Logging
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import uk.gov.hmrc.http.UpstreamErrorResponse
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.clients.SaveAndReturnClient
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.FlashKeys
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.handlers.ErrorHandler
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.DeleteDraftView

import javax.inject.{Inject, Named}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class DeleteDraftController @Inject()(
                                       override val messagesApi: MessagesApi,
                                       @Named("any") auth: StcAuthEnrolledAction,
                                       protected val saveAndReturnClient: SaveAndReturnClient,
                                       val controllerComponents: MessagesControllerComponents,
                                       view: DeleteDraftView,
                                       protected val appConfig: FrontendAppConfig,
                                       protected val errorHandler: ErrorHandler,
                                       processingStatusRepository: ProcessingStatusRepository
                                     )(implicit protected val ec: ExecutionContext) extends FrontendBaseController with I18nSupport with DraftOwnership with Logging {

  def onPageLoad(submissionId: String): Action[AnyContent] = auth.async { implicit request =>
    withOwnDraft(SubmissionId(submissionId)) { userAnswers =>
      Future.successful(Ok(view(userAnswers.submissionId.value)))
    }
  }

  def onSubmit(submissionId: String): Action[AnyContent] = auth.async { implicit request =>
    val id = SubmissionId(submissionId)
    saveAndReturnClient.retrieve(id)
      .flatMap { userAnswers =>
        if (ownsDraft(userAnswers))
          for {
            _ <- saveAndReturnClient.deleteDraft(id)
            _ <- deleteProcessingStatus(id)
          } yield draftDeletedRedirect(id)
        else notFound
      }
      // A missing draft means it is already gone (e.g. a double-click), so treat it as deleted
      .recover { case UpstreamErrorResponse.WithStatusCode(NOT_FOUND) => draftDeletedRedirect(id) }
  }

  private def deleteProcessingStatus(submissionId: SubmissionId): Future[Unit] =
    processingStatusRepository.delete(submissionId).recover { case NonFatal(e) =>
      logger.warn(s"Failed to delete the processing status for deleted draft $submissionId", e)
    }

  private def draftDeletedRedirect(submissionId: SubmissionId): Result =
    Redirect(routes.SubmissionsController.onPageLoad())
      .flashing(FlashKeys.DeletedDraftSubmissionId -> submissionId.value)
}
