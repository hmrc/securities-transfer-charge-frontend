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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers

import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.single.routes as sh03AgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.single.routes as sh03OrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.agents.single.routes as stfAgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.single.routes as stfIndividualRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.single.routes as stfOrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.submission.{SubmissionSystemFailureView, SubmissionValidationFailureView}

import javax.inject.{Inject, Named}

class SubmissionProcessingErrorController @Inject()(
  override val messagesApi: MessagesApi,
  @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
  getData: StcDataRetrievalAction,
  requireData: StcDataRequiredAction,
  val controllerComponents: MessagesControllerComponents,
  systemFailureView: SubmissionSystemFailureView,
  validationFailureView: SubmissionValidationFailureView
) extends FrontendBaseController with I18nSupport {

  // ETMP rejected the submission because of a system failure
  def onSystemFailure(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) { implicit request =>
    val cya = checkYourAnswersCall(request)
    Ok(systemFailureView(request.userAnswers.submissionId.value, cya))
  }

  // ETMP rejected the submission because of validation error(s)
  def onValidationFailure(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) { implicit request =>
    val draft = dashboardRoutes.DraftController.onPageLoad(request.userAnswers.submissionId.value)
    Ok(validationFailureView(request.userAnswers.submissionId.value, draft, checkYourAnswersCall(request)))
  }

  private def checkYourAnswersCall(request: StcDataRequest[?]): Call =
    (request.userAnswers.journeyType, request.request.affinityGroupKey) match {
      case (JourneyType.STF, "agent")  => stfAgentRoutes.CheckYourAnswersController.onPageLoad()
      case (JourneyType.STF, "org")    => stfOrgRoutes.CheckYourAnswersController.onPageLoad()
      case (JourneyType.STF, _)        => stfIndividualRoutes.CheckYourAnswersController.onPageLoad()
      case (JourneyType.SH03, "agent") => sh03AgentRoutes.CheckYourAnswersController.onPageLoad()
      case (JourneyType.SH03, _)       => sh03OrgRoutes.CheckYourAnswersController.onPageLoad()
    }
}
