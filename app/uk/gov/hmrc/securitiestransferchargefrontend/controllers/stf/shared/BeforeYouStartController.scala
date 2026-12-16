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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared

import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents}
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.agents.routes as agentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.routes as individualRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.routes as orgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.AuditModel
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.AuditType.Stf
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.JourneyStatus.StartSubmission
import uk.gov.hmrc.securitiestransferchargefrontend.services.AuditService
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.stf.shared.BeforeYouStartView

import javax.inject.{Inject, Named}

class BeforeYouStartController @Inject()(
                                          override val messagesApi: MessagesApi,
                                          @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
                                          val controllerComponents: MessagesControllerComponents,
                                          view: BeforeYouStartView,
                                          auditService: AuditService
                                        ) extends FrontendBaseController with I18nSupport {

  def onPageLoad(): Action[AnyContent] = stcAuthEnrolled { implicit request =>
    Ok(view(request.affinityGroupKey))
  }

  def onSubmit(): Action[AnyContent] = stcAuthEnrolled { implicit request =>
    auditService.audit(AuditModel(StartSubmission, request.subscriptionId, request.affinityGroup, request.credentialId, None, Stf))
    Redirect(BeforeYouStartController.nextPage(request.affinityGroup))
  }
}

object BeforeYouStartController {

  def nextPage(affinityGroup: AffinityGroup): Call =
    affinityGroup match {
      case AffinityGroup.Individual   => individualRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad()
      case AffinityGroup.Organisation => orgRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad()
      case AffinityGroup.Agent        => agentRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad()
    }
}
