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

import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.StcAuthEnrolledAction
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.services.{BulkStatusService, DashboardService}
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.RecentSubmissionsView

import javax.inject.{Inject, Named}
import scala.concurrent.ExecutionContext

class RecentSubmissionsController @Inject()(
                                             override val messagesApi: MessagesApi,
                                             @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
                                             val controllerComponents: MessagesControllerComponents,
                                             dashboardService: DashboardService,
                                             bulkStatusService: BulkStatusService,
                                             view: RecentSubmissionsView
                                           )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  def onPageLoad(): Action[AnyContent] = stcAuthEnrolled.async { implicit request =>
    val groupId = GroupIdentifier(request.groupIdentifier)

    for {
      recent            <- dashboardService.getRecent(UserId(request.internalId), groupId, request.subscriptionId)
      failedSubmissions <- bulkStatusService.getFailedSubmissions(groupId)
    } yield {
      if (recent.isEmpty && failedSubmissions.isEmpty) {
        Ok(view(request.isIndividual))
      } else {
        Redirect(routes.SubmissionsController.onPageLoad())
      }
    }
  }
}
