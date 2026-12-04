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

package uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.single

import uk.gov.hmrc.securitiestransferchargefrontend.utils.DateTimeFormats
import uk.gov.hmrc.securitiestransferchargefrontend.config.CurrencyFormatter
import com.google.inject.Inject
import play.api.i18n.{I18nSupport, Lang, Messages, MessagesApi}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents}
import play.twirl.api.HtmlFormat
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.SaveAndReturnButton.isReturn
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Mode, NormalMode, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.navigation.Navigator
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.shared.*
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.single.*
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{CyaHtmlData, CyaHtmlRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.TransactionSubmissionService
import uk.gov.hmrc.securitiestransferchargefrontend.services.SingleSubmissionOutcome
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes as submissionErrorRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.services.stf.TaxDueCalculationService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.govuk.summarylist.*
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.stf.individuals.*
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.stf.shared.single.CheckYourAnswersViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.stf.shared.CheckYourAnswersView
import uk.gov.hmrc.securitiestransferchargefrontend.services.ReliefsService
import uk.gov.hmrc.securitiestransferchargefrontend.models.Relief

import javax.inject.Named
import scala.concurrent.{ExecutionContext, Future}

class CheckYourAnswersController @Inject()(
                                            override val messagesApi: MessagesApi,
                                            @Named("individuals") navigator: Navigator,
                                            @Named("individuals") stcAuthEnrolled: StcAuthEnrolledAction,
                                            getData: StcDataRetrievalAction,
                                            requireData: StcDataRequiredAction,
                                            val controllerComponents: MessagesControllerComponents,
                                            view: CheckYourAnswersView,
                                            taxDueCalculationService: TaxDueCalculationService,
                                            reliefsService: ReliefsService,
                                            transactionSubmissionService: TransactionSubmissionService,
                                            cyaHtmlRepository: CyaHtmlRepository
                                          )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  lazy val backLinkCall: Mode => UserAnswers => Call = mode => userAnswers => navigator.previousPage(CheckYourAnswersPage, mode, userAnswers)
  
  def onPageLoad(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async {
    implicit request =>
      implicit val messages: Messages = messagesApi.preferred(request)
      implicit val lang: Lang = messages.lang

      navigator.userAnswersValidator.validate(request.userAnswers).flatMap {
        case Left(redirectCall) => Future.successful(Redirect(redirectCall))
        case Right(true) => reliefsService.getReliefs().map(reliefs => buildCheckYourAnswersPage(request.userAnswers, reliefs))
        case Right(false) => Future.successful(Redirect(navigator.errorPage(CheckYourAnswersPage)))
      }
      
  }

  private def buildCheckYourAnswersPage(userAnswers: UserAnswers, reliefs: Seq[Relief])(implicit messages: Messages, lang: Lang, request: StcDataRequest[AnyContent]): play.api.mvc.Result = {
    val summaryLists = Seq(
      buildSellerDetailsRows(userAnswers)(messages),
      buildTransferDetailsRows(userAnswers)(messages),
      buildSecuritiesDetailsRows(userAnswers)(messages)
    ).map(rows => SummaryListViewModel(rows = rows))

    val taxDueFormatted = taxDueCalculationService.calculateTaxDue(userAnswers, reliefs)
      .map(CurrencyFormatter.currencyFormat)

    val paymentDueDateFormatted = taxDueCalculationService.calculatePaymentDueDate(userAnswers)
      .map(date => DateTimeFormats.formatDate(date)(lang))

    val viewModel = CheckYourAnswersViewModel.fromSummaryLists(
      summaryLists = summaryLists,
      taxDueFormatted = taxDueFormatted,
      paymentDueDateFormatted = paymentDueDateFormatted
    )
    
    val html: HtmlFormat.Appendable = view(viewModel, backLinkCall(NormalMode)(request.userAnswers), routes.CheckYourAnswersController.onSubmit())
    cyaHtmlRepository
      .store(
        CyaHtmlData(
          submissionId = userAnswers.submissionId,
          html = html
        )
      )
    Ok(html)
  }
  
  def onSubmit(): Action[AnyContent] = (stcAuthEnrolled andThen getData andThen requireData).async { implicit request =>
    if isReturn(request) then
      navigator.returnToDashboard(request.userAnswers).map(Redirect)
    else
      transactionSubmissionService
        .submitSingleStf
        .flatMap(nextUrl)
        .map(Redirect)
  }
  
  private def nextUrl(outcome: SingleSubmissionOutcome)(implicit request: StcDataRequest[?]): Future[Call] =
    outcome match {
      case SingleSubmissionOutcome.Submitted         => navigator.nextPage(CheckYourAnswersPage, NormalMode, TransactionSubmissionService.clearedUserAnswers(request))
      case SingleSubmissionOutcome.SystemFailure     => Future.successful(submissionErrorRoutes.SubmissionProcessingErrorController.onSystemFailure())
      case SingleSubmissionOutcome.ValidationFailure => Future.successful(submissionErrorRoutes.SubmissionProcessingErrorController.onValidationFailure())
    }

  def buildYourDetailsRows(userAnswers: UserAnswers)(implicit messages: Messages): Seq[SummaryListRow] = {
    val addressRow = userAnswers.get(ConfirmAddressPage)
      .map(_ => ConfirmAddressSummary.row(userAnswers))
      .orElse(userAnswers.get(StfBuyersAddressPage).map(_ => StfBuyersAddressSummary.row(userAnswers)))
      .getOrElse(ConfirmAddressSummary.row(userAnswers))

    Seq(addressRow)
  }

  def buildSellerDetailsRows(userAnswers: UserAnswers)(implicit messages: Messages): Seq[SummaryListRow] = {
    Seq(
      NameOfSellerSummary.row(userAnswers),
      StfSellerAddressSummary.row(userAnswers)
    ).flatten
  }

  def buildTransferDetailsRows(userAnswers: UserAnswers)(implicit messages: Messages): Seq[SummaryListRow] = {
    val applyingForRelief = userAnswers.get(ApplyingForReliefPage).contains(true)

    val baseRows = Seq(
      ConnectedPersonsSummary.row(userAnswers),
      ApplyingForReliefSummary.row(userAnswers)
    )

    val reliefRow = if (applyingForRelief) {
      WhatReliefAreYouApplyingForSummary.row(userAnswers).toSeq
    } else {
      Seq.empty
    }

    val additionalRows = Seq(
      ChargingPointSummary.row(userAnswers),
      TaxRateSummary.row(userAnswers)
    )

    baseRows ++ reliefRow ++ SecuritiesTargetSummary.row(userAnswers) ++ additionalRows
  }

  def buildSecuritiesDetailsRows(userAnswers: UserAnswers)(implicit messages: Messages): Seq[SummaryListRow] = {
    val purchasingShares = userAnswers.get(PurchasingSharesPage).getOrElse(false)
    val isConnectedPersons = userAnswers.get(ConnectedPersonsPage).contains(true)
    val whatTypeRow = PurchasingSharesSummary.row(userAnswers)

    if (purchasingShares)
      buildSharesDetailsRows(userAnswers, whatTypeRow, isConnectedPersons)
    else
      buildOtherSecuritiesDetailsRows(userAnswers, whatTypeRow, isConnectedPersons)
  }

  private def buildSharesDetailsRows(
                                      userAnswers: UserAnswers,
                                      whatTypeRow: SummaryListRow,
                                      isConnectedPersons: Boolean
                                    )(implicit messages: Messages): Seq[SummaryListRow] = {
    val shareDetailsRows = DetailsOfThisTransferSummary.rows(userAnswers, showMarketValue = isConnectedPersons)
    Seq(whatTypeRow) ++ shareDetailsRows
  }

  private def buildOtherSecuritiesDetailsRows(
                                               userAnswers: UserAnswers,
                                               whatTypeRow: SummaryListRow,
                                               isConnectedPersons: Boolean
                                             )(implicit messages: Messages): Seq[SummaryListRow] = {
    val otherTypeRow = OtherSecuritiesTypeSummary.row(userAnswers).toSeq
    val amountPaidRow = Seq(AmountPaidForSecuritiesSummary.row(userAnswers))
    val marketValueRow = if (isConnectedPersons) {
      Seq(TotalMarketValueSummary.row(userAnswers))
    } else {
      Seq.empty
    }

    Seq(whatTypeRow) ++ otherTypeRow ++ amountPaidRow ++ marketValueRow
  }
}
