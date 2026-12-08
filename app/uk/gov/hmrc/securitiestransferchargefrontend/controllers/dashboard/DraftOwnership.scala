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

import play.api.mvc.{AnyContent, Result}
import play.api.http.Status.NOT_FOUND
import play.api.mvc.Results.NotFound
import uk.gov.hmrc.http.{HeaderCarrier, UpstreamErrorResponse}
import uk.gov.hmrc.securitiestransferchargefrontend.clients.SaveAndReturnClient
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.config.SaveAndReturnRetrievalType.{UserAndGroup, UserOnly}
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcAuthorisedRequest
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.handlers.ErrorHandler
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers

import scala.concurrent.{ExecutionContext, Future}

trait DraftOwnership {

  protected implicit def hc(implicit request: play.api.mvc.RequestHeader): HeaderCarrier

  protected def saveAndReturnClient: SaveAndReturnClient
  protected def appConfig: FrontendAppConfig
  protected def errorHandler: ErrorHandler
  protected implicit def ec: ExecutionContext

  protected def withOwnDraft(submissionId: SubmissionId)(block: UserAnswers => Future[Result])(implicit request: StcAuthorisedRequest[AnyContent]): Future[Result] =
    saveAndReturnClient.retrieve(submissionId)
      .flatMap(userAnswers => if (ownsDraft(userAnswers)) block(userAnswers) else notFound)
      .recoverWith { case UpstreamErrorResponse.WithStatusCode(NOT_FOUND) => notFound }

  protected def notFound(implicit request: StcAuthorisedRequest[AnyContent]): Future[Result] =
    errorHandler.notFoundTemplate.map(NotFound(_))

  protected def ownsDraft(userAnswers: UserAnswers)(implicit request: StcAuthorisedRequest[AnyContent]): Boolean =
    appConfig.saveAndReturnRetrieval match {
      case UserOnly     => userAnswers.userId.value == request.internalId
      case UserAndGroup => userAnswers.groupIdentifier.value == request.groupIdentifier
    }
}
