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
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.{SH03, STF}
import uk.gov.hmrc.securitiestransferchargefrontend.models.NormalMode
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.SubmissionProcessingErrorPage
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.submission.{SubmissionSystemFailureView, SubmissionValidationFailureView}

import javax.inject.{Inject, Named}

class SubmissionProcessingErrorController @Inject()(
                                                     override val messagesApi: MessagesApi,
                                                     @Named("individuals") individualsNavigator: Navigator,
                                                     @Named("organisations") organisationsNavigator: Navigator,
                                                     @Named("agents") agentsNavigator: Navigator,
                                                     @Named("orgSh03") orgSh03Navigator: Navigator,
                                                     @Named("agentsSh03") agentsSh03Navigator: Navigator,
                                                     @Named("any") stcAuthEnrolled: StcAuthEnrolledAction,
                                                     getData: StcDataRetrievalAction,
                                                     requireData: StcDataRequiredAction,
                                                     val controllerComponents: MessagesControllerComponents,
                                                     systemFailureView: SubmissionSystemFailureView,
                                                     validationFailureView: SubmissionValidationFailureView
                                                   ) extends FrontendBaseController with I18nSupport {

  // ETMP rejected the submission because of a system failure
  def onSystemFailure(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) { implicit request =>
    Ok(systemFailureView(request.userAnswers.submissionId.value, checkYourAnswers))
  }

  // ETMP rejected the submission because of validation error(s)
  def onValidationFailure(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData) { implicit request =>
    val draft = dashboardRoutes.DraftController.onPageLoad(request.userAnswers.submissionId.value)
    Ok(validationFailureView(request.userAnswers.submissionId.value, draft, checkYourAnswers))
  }

  private def checkYourAnswers(implicit request: StcDataRequest[?]) =
    navigatorFor(request).previousPage(SubmissionProcessingErrorPage, NormalMode, request.userAnswers)

  private def navigatorFor(request: StcDataRequest[?]): Navigator =
    (request.userAnswers.journeyType, request.request.affinityGroup) match {
      case (STF, AffinityGroup.Organisation) => organisationsNavigator
      case (STF, AffinityGroup.Agent)        => agentsNavigator
      case (STF, _)                          => individualsNavigator
      case (SH03, AffinityGroup.Agent)       => agentsSh03Navigator
      case (SH03, _)                         => orgSh03Navigator
    }
}
