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

import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.routes as sh03AgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.single.routes as sh03AgentSingleRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.bulk.routes as sh03AgentBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.routes as sharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.ReasonForPurchase
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.NavigationHelper
import uk.gov.hmrc.securitiestransferchargefrontend.pages.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.fileUpload.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.SH03
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.shared.CheckYourAnswersPage

class BackwardsRoutes(defaultPage: Call):

  val navHelper: NavigationHelper = new NavigationHelper(defaultPage)

  import navHelper.*

  private def amountPaidForSharesOrMarketValue(userAnswers: UserAnswers): Call =
    dataDependent(ConnectedPersonsPage, userAnswers) { connected =>
      if (connected)
        sh03AgentSingleRoutes.TotalMarketValueController.onPageLoad(NormalMode)
      else
        sh03AgentSingleRoutes.AmountPaidForSharesController.onPageLoad(NormalMode)
    }

  def predecessorRoutes(page: Page, mode: Mode): Option[UserAnswers] => Call = mode match {
    case NormalMode => normalRoutes(page)
    case CheckMode => checkRoutes(page)
  }
  
  def normalRoutes(page: Page): Option[UserAnswers] => Call = page match {
    case HowToNotifyAboutShareBuybackPage => _ => sharedRoutes.BeforeYouStartController.onPageLoad()
    case AgentReferencePage => _ => sh03AgentRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
    case CompanyDetailsPage => _ => sh03AgentSingleRoutes.AgentReferenceController.onPageLoad(NormalMode)
    case ReasonForPurchasePage => _ => sh03AgentSingleRoutes.CompanyDetailsController.onPageLoad(NormalMode)
    case TreasurySharesPage => _ => sh03AgentSingleRoutes.ReasonForPurchaseController.onPageLoad(NormalMode)
    case ConnectedPersonsPage => _.fold(defaultPage) { userAnswers =>
      dataDependent(ReasonForPurchasePage, userAnswers) {
        case ReasonForPurchase.ForCancellation => sh03AgentSingleRoutes.TreasurySharesController.onPageLoad(NormalMode)
        case ReasonForPurchase.ToPlaceIntoTreasury => sh03AgentSingleRoutes.ReasonForPurchaseController.onPageLoad(NormalMode)
      }
    }
    case ApplyingForReliefPage => _ => sh03AgentSingleRoutes.ConnectedPersonsController.onPageLoad(NormalMode)
    case WhatReliefAreYouApplyingForPage => _ => sh03AgentSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)

    case DetailsOfThisSharePurchasePage => _.fold(defaultPage) { userAnswers =>
      dataDependent(ApplyingForReliefPage, userAnswers) { applyingForRelief =>
        if (applyingForRelief)
          sh03AgentSingleRoutes.WhatReliefAreYouApplyingForController.onPageLoad(NormalMode)
        else
          sh03AgentSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)
      }
    }
    case AmountPaidForSharesPage => _ => sh03AgentSingleRoutes.DetailsOfThisSharePurchaseController.onPageLoad(NormalMode)
    case TotalMarketValuePage => _ => sh03AgentSingleRoutes.AmountPaidForSharesController.onPageLoad(NormalMode)
    case MaximumAmountPaidPage => _.fold(defaultPage)(amountPaidForSharesOrMarketValue)

    case MinimumAmountPaidPage => _ => sh03AgentSingleRoutes.MaximumAmountPaidController.onPageLoad(NormalMode)
    case ChargingPointPage => _.fold(defaultPage) { userAnswers =>
      dataDependent(CompanyDetailsPage, userAnswers) { companyDetails =>
        if (companyDetails.isPlc)
          sh03AgentSingleRoutes.MinimumAmountPaidController.onPageLoad(NormalMode)
        else
          amountPaidForSharesOrMarketValue(userAnswers)
      }
    }
    case RoleAtPurchasingCompanyPage => _ => sh03AgentSingleRoutes.ChargingPointController.onPageLoad(NormalMode)
    case SubmissionProcessingErrorPage => _ => sh03AgentSingleRoutes.CheckYourAnswersController.onPageLoad()
    case CheckYourAnswersPage => _ => sh03AgentSingleRoutes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)
    case BulkAgentReferencePage => _ => sh03AgentRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
    case BulkCompanyDetailsPage => _ => sh03AgentBulkRoutes.AgentReferenceController.onPageLoad(NormalMode)
    case BulkRoleAtPurchasingCompanyPage => _ => routes.FileUploadController.onPageLoad(SH03)
    case CannotSubmitFormErrorPage | BulkCheckYourAnswersPage => _ => sh03AgentBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)
    case _ => _ => defaultPage
  }
  
  private def checkRoutes(page: Page): Option[UserAnswers] => Call = page match {
    case BulkRoleAtPurchasingCompanyPage | BulkAgentReferencePage | BulkCompanyDetailsPage => _ => sh03AgentBulkRoutes.CheckYourAnswersController.onPageLoad()
    case _ => _ => sh03AgentSingleRoutes.CheckYourAnswersController.onPageLoad()
  }
