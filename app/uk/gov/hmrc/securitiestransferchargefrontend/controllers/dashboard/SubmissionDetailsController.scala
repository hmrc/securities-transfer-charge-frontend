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
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.ProcessingStatus
import uk.gov.hmrc.securitiestransferchargefrontend.services.{BulkStatusService, DashboardService}
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.{PartialFailureBannerViewModel, SubmissionDetailsViewModel}
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.SubmissionDetailsView

import java.time.Clock
import javax.inject.{Inject, Named}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class SubmissionDetailsController @Inject()(
                                       override val messagesApi: MessagesApi,
                                       @Named("any") auth: StcAuthEnrolledAction,
                                       getData: StcDataRetrievalAction,
                                       val controllerComponents: MessagesControllerComponents,
                                       view: SubmissionDetailsView,
                                       dashboardService: DashboardService,
                                       bulkStatusService: BulkStatusService,
                                       appConfig: FrontendAppConfig,
                                       clock: Clock
                                     )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport with Logging {

  def onPageLoad(submissionId: String): Action[AnyContent] = (auth andThen getData).async {
    implicit request =>
      val subscriptionId = request.request.subscriptionId
      val subId = SubmissionId(submissionId)
      val isAgent = request.request.isAgent

      val group = GroupIdentifier(request.request.groupIdentifier)

      for {
        sttSubmission  <- dashboardService.getSubmission(subscriptionId, subId)
        partialFailure <- partialFailureFor(group, subId)
      } yield {
        val viewModel = SubmissionDetailsViewModel.build(submission = sttSubmission, isAgent)
        val banner    = partialFailure.flatMap(PartialFailureBannerViewModel.build(_, request.request.affinityGroup, clock, appConfig.processingStatusTtl.toInt))

        Ok(view(viewModel, banner))
      }
  }

  // The banner is extra information, so if the lookup fails the submission details are still shown, without it
  private def partialFailureFor(group: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]] =
    bulkStatusService.getPartiallyFailed(group, submissionId).recover { case NonFatal(e) =>
      logger.warn(s"Unable to retrieve the partial failure status for submission $submissionId, so the page is shown without the partial failure banner", e)
      None
    }
}
