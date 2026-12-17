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

package uk.gov.hmrc.securitiestransferchargefrontend.navigation.sh03.organisations

import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.fileUpload.routes as fileUploadRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.routes as sh03OrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.single.routes as sh03OrgSingleRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.routes as sharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.bulk.routes as sh03OrgBulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.SH03
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.ReasonForPurchase
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.NavigationHelper
import uk.gov.hmrc.securitiestransferchargefrontend.pages.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.{BulkCheckYourAnswersPage, BulkCompanyDetailsPage, BulkRoleAtPurchasingCompanyPage, CannotSubmitFormErrorPage}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.shared.CheckYourAnswersPage

import scala.util.Try

class BackwardsRoutes(defaultPage: Call):

  val navHelper: NavigationHelper = new NavigationHelper(defaultPage)

  import navHelper.*

  private def amountPaidForSharesOrMarketValue(userAnswers: UserAnswers): Call =
    dataDependent(ConnectedPersonsPage, userAnswers) { connected =>
      if (connected)
        sh03OrgSingleRoutes.TotalMarketValueController.onPageLoad(NormalMode)
      else
        sh03OrgSingleRoutes.AmountPaidForSharesController.onPageLoad(NormalMode)
    }

  def predecessorRoutes(page: Page, mode: Mode): Option[UserAnswers] => Call = mode match {
    case NormalMode => normalRoutes(page)
    case CheckMode => checkRoutes(page)
  }

  def normalRoutes(page: Page): Option[UserAnswers] => Call = page match {
    case HowToNotifyAboutShareBuybackPage => _ => sharedRoutes.BeforeYouStartController.onPageLoad()
    case CompanyDetailsPage => _ => sh03OrgRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
    case ReasonForPurchasePage => _ => sh03OrgSingleRoutes.CompanyDetailsController.onPageLoad(NormalMode)
    case TreasurySharesPage => _ => sh03OrgSingleRoutes.ReasonForPurchaseController.onPageLoad(NormalMode)
    case ConnectedPersonsPage =>
      _.fold(defaultPage) { userAnswers =>
        dataDependent(ReasonForPurchasePage, userAnswers) {
          case ReasonForPurchase.ForCancellation => sh03OrgSingleRoutes.TreasurySharesController.onPageLoad(NormalMode)
          case ReasonForPurchase.ToPlaceIntoTreasury => sh03OrgSingleRoutes.ReasonForPurchaseController.onPageLoad(NormalMode)
        }
      }
    case ApplyingForReliefPage => _ => sh03OrgSingleRoutes.ConnectedPersonsController.onPageLoad(NormalMode)
    case WhatReliefAreYouApplyingForPage => _ => sh03OrgSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)

    case DetailsOfThisSharePurchasePage =>
      _.fold(defaultPage) { userAnswers =>
        dataDependent(ApplyingForReliefPage, userAnswers) { applyingForRelief =>
          if (applyingForRelief)
            sh03OrgSingleRoutes.WhatReliefAreYouApplyingForController.onPageLoad(NormalMode)
          else
            sh03OrgSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)
        }
      }
    case AmountPaidForSharesPage => _ => sh03OrgSingleRoutes.DetailsOfThisSharePurchaseController.onPageLoad(NormalMode)
    case TotalMarketValuePage => _ => sh03OrgSingleRoutes.AmountPaidForSharesController.onPageLoad(NormalMode)
    case MaximumAmountPaidPage => _.fold(defaultPage)(amountPaidForSharesOrMarketValue)

    case MinimumAmountPaidPage => _ => sh03OrgSingleRoutes.MaximumAmountPaidController.onPageLoad(NormalMode)
    case ChargingPointPage =>
      _.fold(defaultPage) { userAnswers =>
        dataDependent(CompanyDetailsPage, userAnswers) { companyDetails =>
          if (companyDetails.isPlc)
            sh03OrgSingleRoutes.MinimumAmountPaidController.onPageLoad(NormalMode)
          else
            amountPaidForSharesOrMarketValue(userAnswers)
        }
      }
    case RoleAtPurchasingCompanyPage => _ => sh03OrgSingleRoutes.ChargingPointController.onPageLoad(NormalMode)
    case SubmissionProcessingErrorPage => _ => sh03OrgSingleRoutes.CheckYourAnswersController.onPageLoad()
    case CheckYourAnswersPage => _ => sh03OrgSingleRoutes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)

    case BulkCompanyDetailsPage => _ => sh03OrgRoutes.HowToNotifyAboutShareBuybackController.onPageLoad()
    case BulkRoleAtPurchasingCompanyPage => _ => fileUploadRoutes.FileUploadController.onPageLoad(SH03)
    case CannotSubmitFormErrorPage => _ => sh03OrgBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)
    case BulkCheckYourAnswersPage => _ => sh03OrgBulkRoutes.RoleAtPurchasingCompanyController.onPageLoad(NormalMode)

    case _ => _ => defaultPage
  }

  private def checkRoutes(page: Page): Option[UserAnswers] => Call = page match {
    case BulkCompanyDetailsPage | BulkRoleAtPurchasingCompanyPage =>
      _.fold(defaultPage) { userAnswers =>
        Try(userAnswers.getFileUploadReference()).toOption match {
          case Some(reference) => sh03OrgBulkRoutes.CheckYourAnswersController.onPageLoad(reference)
          case None => defaultPage
        }
      }

    case _ =>
      _ => sh03OrgSingleRoutes.CheckYourAnswersController.onPageLoad()
  }