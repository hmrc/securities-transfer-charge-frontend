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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk

import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents, Result}
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes.JourneyRecoveryController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes as sh03SharedBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.isReturn
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.RoleAtPurchasingCompanyFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.YourFileWillNotBeSavedController.FromRole
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.RoleAtPurchasingCompany
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.BulkRoleAtPurchasingCompanyPage
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.agents.bulk.RoleAtPurchasingCompanyView

import javax.inject.{Inject, Named}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try

class RoleAtPurchasingCompanyController @Inject()(
                                                   override val messagesApi: MessagesApi,
                                                   @Named("agentsSh03") navigator: Navigator,
                                                   @Named("agents") stcAuthEnrolled: StcAuthEnrolledAction,
                                                   getData: StcDataRetrievalAction,
                                                   requireData: StcDataRequiredAction,
                                                   formProvider: RoleAtPurchasingCompanyFormProvider,
                                                   val controllerComponents: MessagesControllerComponents,
                                                   view: RoleAtPurchasingCompanyView,
                                                   answerPersistenceService: AnswerPersistenceService
                                                 )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  private def form(implicit request: StcDataRequest[_]) =
    formProvider(request.request.affinityGroupKey)

  lazy val backLinkCall: Mode => UserAnswers => Call =
    mode => userAnswers => navigator.previousPage(BulkRoleAtPurchasingCompanyPage, mode, userAnswers)

  def onPageLoad(mode: Mode, fileUploadReference: Option[String] = None): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>

      val preparedForm = request.userAnswers.get(BulkRoleAtPurchasingCompanyPage) match {
        case None => form
        case Some(value) => form.fill(value)
      }
      
      val referenceOpt = fileUploadReference.orElse(Try(request.userAnswers.getFileUploadReference()).toOption)
      
      referenceOpt match {
        case Some(ref) =>
          val updatedAnswers = request.userAnswers.setFileUploadReference(ref)
          answerPersistenceService.save(updatedAnswers).map { _ =>
            Ok(view(preparedForm, mode, backLinkCall(mode)(updatedAnswers)))
          }
        case None => Future.successful(Redirect(JourneyRecoveryController.onPageLoad()))
      }
  }

  def onSubmit(mode: Mode): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>
      form.bindFromRequest().fold(
        formWithErrors =>
          Future.successful(BadRequest(view(formWithErrors, mode, backLinkCall(mode)(request.userAnswers)))),

        value => {
          Try(request.userAnswers.getFileUploadReference()).toOption match {
            case Some(_) if value.role == RoleAtPurchasingCompany.unsupportedRole =>
              removeRoleAndRedirect

            // The file is only dropped if the user confirms Return to dashboard on the next page
            case Some(_) if isReturn(request) =>
              for {
                updatedAnswers <- Future.fromTry(request.userAnswers.set(BulkRoleAtPurchasingCompanyPage, value))
                _              <- answerPersistenceService.save(updatedAnswers)
              } yield Redirect(sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad(FromRole, mode))

            case Some(_) =>
              for {
                updatedAnswers <- Future.fromTry(request.userAnswers.set(BulkRoleAtPurchasingCompanyPage, value))
                _              <- answerPersistenceService.save(updatedAnswers)
                nextPage       <- navigator.nextPage(BulkRoleAtPurchasingCompanyPage, mode, updatedAnswers)
              } yield Redirect(nextPage)

            case None =>
              Future.successful(Redirect(JourneyRecoveryController.onPageLoad()))
          }
        }
      )
  }

  // The role is removed either way. Save and return goes to the 'Your file will not be saved' page,
  // so the file is only dropped if the user confirms Return to dashboard there.
  private def removeRoleAndRedirect(implicit request: StcDataRequest[AnyContent]): Future[Result] =
    for {
      updatedAnswers <- Future.fromTry(request.userAnswers.remove(BulkRoleAtPurchasingCompanyPage))
      _              <- answerPersistenceService.save(updatedAnswers.setNextPage(routes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)))
    } yield Redirect(
      if isReturn(request) then sh03SharedBulkRoutes.YourFileWillNotBeSavedController.onPageLoad(FromRole, NormalMode)
      else routes.CannotSubmitFormErrorController.onPageLoad()
    )
}