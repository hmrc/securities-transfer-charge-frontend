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
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.services.DashboardService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PaidChargesViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.PaidChargesView

import javax.inject.{Inject, Named}
import scala.concurrent.ExecutionContext

class PaidChargesController @Inject()(
                                       override val messagesApi: MessagesApi,
                                       @Named("any") auth: StcAuthEnrolledAction,
                                       val controllerComponents: MessagesControllerComponents,
                                       view: PaidChargesView,
                                       dashboardService: DashboardService
                                     )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport with Logging {

  def onPageLoad(submissionId: String, transferNumber: Int): Action[AnyContent] = auth.async {
    implicit request =>
      dashboardService.getSubmission(request.subscriptionId, SubmissionId(submissionId)).map { submission =>
        submission.transferAt(transferNumber) match {
          case None =>
            logger.warn(s"Submission $submissionId has no transfer number $transferNumber")
            Redirect(routes.JourneyRecoveryController.onPageLoad())
          case Some(transfer) if PaidChargesViewModel.paidCharges(transfer).isEmpty =>
            Redirect(dashboardRoutes.TransferDetailsController.onPageLoad(submissionId, transferNumber))
          case Some(transfer) =>
            Ok(view(PaidChargesViewModel.build(submission.submissionId, transferNumber, transfer)))
        }
      }
  }
}
