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

package uk.gov.hmrc.securitiestransferchargefrontend.navigation.stf.organisations

import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.fileUpload.routes as bulkRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.routes as orgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.single.routes as orgSingleRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.routes as stfSharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.single.routes as stfSingleCyaRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.STF
import uk.gov.hmrc.securitiestransferchargefrontend.models.{CheckMode, Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.NavigationHelper
import uk.gov.hmrc.securitiestransferchargefrontend.pages.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.bulk.BulkCheckYourAnswersPage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.shared.{CheckYourAnswersPage, HowToNotifyAboutSecuritiesTransferPage}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.single.*

class BackwardsRoutes(defaultPage: Call):

  val navHelper: NavigationHelper = new NavigationHelper(defaultPage)

  import navHelper.*

  def predecessorRoutes(page: Page, mode: Mode): Option[UserAnswers] => Call = mode match {
    case NormalMode => normalRoutes(page)
    case CheckMode => checkRoutes(page)
  }
  
  def normalRoutes(page: Page): Option[UserAnswers] => Call = page match {

    case HowToNotifyAboutSecuritiesTransferPage => _ => stfSharedRoutes.BeforeYouStartController.onPageLoad()
    case ConfirmAddressPage => _ => orgRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad()
    case StfBuyersAddressPage => _ => orgRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad()
    case NameOfSellerPage => _ => orgSingleRoutes.ConfirmAddressController.onPageLoad()
    case ConnectedPersonsPage => _ => orgSingleRoutes.StfSellerAddressController.onPageLoad(NormalMode)
    case ApplyingForReliefPage => _ => orgSingleRoutes.ConnectedPersonsController.onPageLoad(NormalMode)
    case WhatReliefAreYouApplyingForPage => _ => orgSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)
    case SecuritiesTargetPage => _.fold(defaultPage) { userAnswers =>
      dataDependent(ApplyingForReliefPage, userAnswers) {
        case true => orgSingleRoutes.WhatReliefAreYouApplyingForController.onPageLoad(NormalMode)
        case false => orgSingleRoutes.ApplyingForReliefController.onPageLoad(NormalMode)
      }
    }
    case ChargingPointPage => _ => orgSingleRoutes.SecuritiesTargetController.onPageLoad(NormalMode)
    case TaxRatePage => _ => orgSingleRoutes.ChargingPointController.onPageLoad(NormalMode)
    case PurchasingSharesPage => _ => orgSingleRoutes.TaxRateController.onPageLoad(NormalMode)
    case OtherSecuritiesTypePage => _ => orgSingleRoutes.PurchasingSharesController.onPageLoad(NormalMode)
    case DetailsOfThisTransferPage => _ => orgSingleRoutes.PurchasingSharesController.onPageLoad(NormalMode)
    case AmountPaidForSecuritiesPage => _ => orgSingleRoutes.OtherSecuritiesTypeController.onPageLoad(NormalMode)
    case TotalMarketValuePage => _ => orgSingleRoutes.AmountPaidForSecuritiesController.onPageLoad(NormalMode)
    case SubmissionProcessingErrorPage => _ => orgSingleRoutes.CheckYourAnswersController.onPageLoad()
    case CheckYourAnswersPage => _.fold(defaultPage) { userAnswers =>
      dataDependent(PurchasingSharesPage, userAnswers) { isPurchasingShares =>
        if (isPurchasingShares) {
          orgSingleRoutes.DetailsOfThisTransferController.onPageLoad(NormalMode)
        } else {
          dataDependent(ConnectedPersonsPage, userAnswers) { isConnectedPersons =>
            if (isConnectedPersons)
              orgSingleRoutes.TotalMarketValueController.onPageLoad(NormalMode)
            else
              orgSingleRoutes.AmountPaidForSecuritiesController.onPageLoad(NormalMode)
          }
        }
      }
    }
    case BulkCheckYourAnswersPage => _ =>  bulkRoutes.FileUploadController.onPageLoad(STF)
    case _ => _ => defaultPage
  }
  
  private def checkRoutes(page: Page): Option[UserAnswers] => Call = page match {
    case _ => _ => stfSingleCyaRoutes.CheckYourAnswersController.onPageLoad()
  }
