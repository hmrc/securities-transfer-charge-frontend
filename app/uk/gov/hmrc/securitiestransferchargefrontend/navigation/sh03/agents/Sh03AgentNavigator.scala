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

package uk.gov.hmrc.securitiestransferchargefrontend.navigation.sh03.agents

import com.google.inject.Singleton
import play.api.mvc.{Call, Request}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.single.routes as sh03AgentSingleRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{SubmissionId, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Mode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.sh03.agents
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.{BulkAgentReferencePage, BulkCheckYourAnswersPage, BulkCompanyDetailsPage, BulkRoleAtPurchasingCompanyPage}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.shared.CheckYourAnswersPage
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.SessionRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.AnswerPersistenceService

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class Sh03AgentNavigator @Inject()(answerPersistenceService: AnswerPersistenceService, appConfig: FrontendAppConfig, sessionRepo: SessionRepository)
                                  (implicit ec: ExecutionContext) extends AbstractModeNavigator with PersistentNavigator:

  override lazy val dashboardPage: Call = dashboardRoutes.DashboardController.onPageLoad()
  override val sessionRepository: SessionRepository = sessionRepo
  val defaultPage: Call = routes.JourneyRecoveryController.onPageLoad()
  val errorPages: List[Call] = List(defaultPage)

  // A bulk upload is not kept on Save and return, so the draft must not point at it.
  override protected def prepareForReturn(userAnswers: UserAnswers): UserAnswers =
    userAnswers.clearFileUploadReference()

  val forwardRoutes: ForwardRoutes = new ForwardRoutes(answerPersistenceService, defaultPage, errorPages,appConfig)
  val backwardsRoutes: BackwardsRoutes = new BackwardsRoutes(defaultPage)

  override def forwardRoutes(page: Page, mode: Mode)(implicit hc: HeaderCarrier): UserAnswers => Future[Call] =
    forwardRoutes.forwardRoutes(page, mode)(hc)

  override def predecessorRoutes(page: Page, mode: Mode): Option[UserAnswers] => Call =
    backwardsRoutes.predecessorRoutes(page, mode)

  def errorPage(forPage: Page): Call = forPage match {
    case _ => defaultPage
  }

  val checkRouteMap: Page => UserAnswers => Call = _ => _ => routes.CheckYourAnswersController.onPageLoad()

  def restore(submissionId: SubmissionId, userId: UserId)(implicit request: Request[?]): Future[UserAnswers] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
    answerPersistenceService.load(submissionId, userId)
  }

  val userAnswersValidator: UserAnswersValidator = new UserAnswersValidator(this) {

    override protected val startPage: GettablePage[?] = AgentReferencePage

    override protected lazy val pageCallMap: PageCallBiMap =
      PageCallBiMapBuilder()
        .addMapping(AgentReferencePage, sh03AgentSingleRoutes.AgentReferenceController.onPageLoad)
        .addMapping(CompanyDetailsPage, sh03AgentSingleRoutes.CompanyDetailsController.onPageLoad)
        .addMapping(ReasonForPurchasePage, sh03AgentSingleRoutes.ReasonForPurchaseController.onPageLoad)
        .addMapping(TreasurySharesPage, sh03AgentSingleRoutes.TreasurySharesController.onPageLoad)
        .addMapping(ConnectedPersonsPage, sh03AgentSingleRoutes.ConnectedPersonsController.onPageLoad)
        .addMapping(ApplyingForReliefPage, sh03AgentSingleRoutes.ApplyingForReliefController.onPageLoad)
        .addMapping(WhatReliefAreYouApplyingForPage, sh03AgentSingleRoutes.WhatReliefAreYouApplyingForController.onPageLoad)
        .addMapping(DetailsOfThisSharePurchasePage, sh03AgentSingleRoutes.DetailsOfThisSharePurchaseController.onPageLoad)
        .addMapping(AmountPaidForSharesPage, sh03AgentSingleRoutes.AmountPaidForSharesController.onPageLoad)
        .addMapping(TotalMarketValuePage, sh03AgentSingleRoutes.TotalMarketValueController.onPageLoad)
        .addMapping(MaximumAmountPaidPage, sh03AgentSingleRoutes.MaximumAmountPaidController.onPageLoad)
        .addMapping(MinimumAmountPaidPage, sh03AgentSingleRoutes.MinimumAmountPaidController.onPageLoad)
        .addMapping(ChargingPointPage, sh03AgentSingleRoutes.ChargingPointController.onPageLoad)
        .addMapping(RoleAtPurchasingCompanyPage, sh03AgentSingleRoutes.RoleAtPurchasingCompanyController.onPageLoad)
        .addMappingNoCheck(CheckYourAnswersPage, sh03AgentSingleRoutes.CheckYourAnswersController.onPageLoad)
        .addMapping(BulkAgentReferencePage, sh03AgentBulkRoutes.AgentReferenceController.onPageLoad)
        .addMapping(BulkCompanyDetailsPage, sh03AgentBulkRoutes.CompanyDetailsController.onPageLoad)
        .addMapping(BulkRoleAtPurchasingCompanyPage, mode => sh03AgentBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(mode, None))
        .addMappingNoCheck(BulkCheckYourAnswersPage, sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad)
        .build

    override protected def pageHasValidDataAtPath(userAnswers: UserAnswers, page: GettablePage[_]): Boolean = page match {
      case AgentReferencePage => true // Optional data, so always valid
      case _ => super.pageHasValidDataAtPath(userAnswers, page)
    }
  }
