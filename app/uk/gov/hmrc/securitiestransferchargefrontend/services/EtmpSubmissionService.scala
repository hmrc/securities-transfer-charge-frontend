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

package uk.gov.hmrc.securitiestransferchargefrontend.services

import play.api.Logging
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.clients.EtmpSubmissionClient
import uk.gov.hmrc.securitiestransferchargefrontend.domain.TransferType.{SH03, STF}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{SubmissionId, SubscriptionId, TransferType}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{Relief, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.bulk.CompanyDetails
import uk.gov.hmrc.securitiestransferchargefrontend.models.shared.AgentReference
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.ValidatedStcRow
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.*
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.shared.RoleAtPurchasingCompany
import uk.gov.hmrc.securitiestransferchargefrontend.utils.DateTimeFormats
import uk.gov.hmrc.securitiestransferchargefrontend.pages.QuestionPage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.RoleAtPurchasingCompanyPage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk.{BulkCompanyDetailsPage, BulkRoleAtPurchasingCompanyPage}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.bulk.BulkAgentReferencePage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.shared.AgentReferencePage

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Success

trait EtmpSubmissionService:
  def submitSingleStf(subscriptionId: SubscriptionId, userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])(implicit hc: HeaderCarrier): Future[SubmissionCreateResponse]
  def submitSingleSh03(subscriptionId: SubscriptionId, userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])(implicit hc: HeaderCarrier): Future[SubmissionCreateResponse]
  def submitBulkStf(subscriptionId: SubscriptionId, rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])(implicit hc: HeaderCarrier): Future[SubmissionCreateResponse]
  def submitBulkSH03(subscriptionId: SubscriptionId, rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])(implicit hc: HeaderCarrier): Future[SubmissionCreateResponse]

  def getTransaction(subscriptionId: SubscriptionId, utrn: String)(implicit hc: HeaderCarrier): Future[GetTransactionResult]

  def getSubmissionDataStf(userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Option[(SingleTransferRequest, StfTransaction)]
  def getSubmissionDataSh03(userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Option[(SingleTransferDeclaration, SingleTransferRequest)]
  def getBulkSubmissionDataStf(rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Seq[SingleTransferRequest]
  def getBulkSubmissionDataSh03(rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Option[(SingleTransferDeclaration, Seq[SingleTransferRequest])]

class EtmpSubmissionServiceImpl @Inject() (etmpSubmissionsClient: EtmpSubmissionClient)(implicit ec: ExecutionContext) extends EtmpSubmissionService with Logging:
  override def submitSingleStf (subscriptionId: SubscriptionId, userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
                               (implicit hc: HeaderCarrier): Future[SubmissionCreateResponse] = {
    userAnswers.get(StfTransaction).map { stfSingleReq =>
      unlessReliefUnknown(userAnswers) {
        val stfReq = UserAnswersTransforms.toStfRequest(stfSingleReq, affinityData, reliefs)
        val etmpPayload = SubmissionBatchPayload.stfPayload(List(stfReq))
        submitBatchTransfer(subscriptionId, userAnswers, etmpPayload)
      }
    }.getOrElse(handleSubmitSingleFailure(STF, userAnswers.submissionId))
  }

  override def submitSingleSh03(subscriptionId: SubscriptionId, userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
                               (implicit hc: HeaderCarrier): Future[SubmissionCreateResponse] = {
    userAnswers.get(Sh03Transaction).map { sh03SingleReq =>
      unlessReliefUnknown(userAnswers) {
        val sh03Req = UserAnswersTransforms.toSh03Request(sh03SingleReq, affinityData, reliefs)
        val declaration = createDeclaration(userAnswers)
        val etmpPayload = SubmissionBatchPayload.sh03Payload(declaration, List(sh03Req))
        submitBatchTransfer(subscriptionId, userAnswers, etmpPayload)
      }
    }.getOrElse(handleSubmitSingleFailure(SH03, userAnswers.submissionId))
  }

  private val submissionFailure = Future.successful(SubmissionCreateResponseFailure)

  // The relief percentage submitted comes from the list of reliefs. If a claimed relief is not in it we cannot say what
  // percentage to submit, so the submission fails and is not sent.
  private def unlessReliefUnknown(userAnswers: UserAnswers)(submit: => Future[SubmissionCreateResponse]): Future[SubmissionCreateResponse] =
    try submit
    catch
      case e: UnknownReliefException =>
        logger.warn(s"Not submitting ${userAnswers.submissionId}: ${e.getMessage}")
        submissionFailure

  private def handleSubmitSingleFailure(transferType: TransferType, submissionId: SubmissionId): Future[SubmissionCreateResponse] = {
    logger.warn(s"Failed to submit single ${transferType.toString} transaction $submissionId - could not parse user answers.")
    submissionFailure
  }
  
  override def submitBulkStf(subscriptionId: SubscriptionId, rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
                            (implicit hc: HeaderCarrier): Future[SubmissionCreateResponse] =
    unlessReliefUnknown(userAnswers) {
      val requests = getBulkSubmissionDataStf(rows, userAnswers, affinityData, reliefs)
      val etmpPayload = SubmissionBatchPayload.stfPayload(requests)
      submitBatchTransfer(subscriptionId, userAnswers, etmpPayload)
    }

  override def submitBulkSH03(subscriptionId: SubscriptionId, rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
                             (implicit hc: HeaderCarrier): Future[SubmissionCreateResponse] = {
    unlessReliefUnknown(userAnswers) {
      getBulkSubmissionDataSh03(rows, userAnswers, affinityData, reliefs).map { case (declaration, requests) =>
        val etmpPayload = SubmissionBatchPayload.sh03Payload(declaration, requests)
        submitBatchTransfer(subscriptionId, userAnswers, etmpPayload)
      }.getOrElse {
        logger.warn(s"Failed to submit bulks SH03 transaction ${userAnswers.submissionId} - could not get company details.")
        submissionFailure
      }
    }
  }

  private def getAgentReference(userAnswers: UserAnswers): Option[String] =
    (userAnswers.data \ BulkAgentReferencePage.toString).asOpt[String]

  private def getCompanyDetails(userAnswers: UserAnswers): Option[CompanyDetails] = {
    (userAnswers.data \ BulkCompanyDetailsPage.toString).asOpt[CompanyDetails]
  }
    
  private val formatter  = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.UK)

  private val toSubmissionCreateResponse: UserAnswers => StcTransactionCreateResponse => SubmissionCreateResponse = userAnswers => {
    case StcTransactionCreateProcessed(body) => toSubmissionCreateResponseSuccess(userAnswers, body)
    case _                                   => SubmissionCreateResponseFailure
  }

  // The submissions service answers 201 whatever ETMP returns and reports a rejection as a failed charge carrying
  // ETMP's error code. These are the ETMP business error codes that mean the submission was invalid (002, 037, 038).
  // Every other code is treated as a system failure, including the submissions service's own 500 and
  // INTERNAL_SERVER_ERROR and 136 (duplicate transaction), which is still to be decided (STOSB-2868).
  private val validationErrorCodes: Set[String] = Set("002", "037", "038")

  // Codes that are expected to lead to a system failure. Any other code is unexpected and is logged as an error, so that
  // a new ETMP code does not go unnoticed.
  private val knownSystemFailureCodes: Set[String] = Set("500", "INTERNAL_SERVER_ERROR", "136", "400")

  private def toSubmissionCreateResponseSuccess(userAnswers: UserAnswers, processed: StcTransactionCreateProcessedBody): SubmissionCreateResponse = {
    val charges   = processed.charges
    val successes = charges.collect(getStcChargeSuccess)
    val failures  = charges.collect(getStcChargeFailure)

    lazy val failedRecords: RowToFailureMap =
      failures
        .map(f => f.recordId -> s"${f.errorCode}: ${f.errorText}")
        .toMap

    if successes.isEmpty then
      logRejection(userAnswers, failures)
      return
        if failures.exists(f => validationErrorCodes.contains(f.errorCode)) then SubmissionCreateResponseValidationFailure
        else SubmissionCreateResponseFailure
    end if

    val submissionId     = userAnswers.submissionId
    val utrn             = successes.head.utrn
    val chargeReferences = successes.map(_.chargeReference)
    val taxDue           = successes.map(_.chargeAmount).sum
    val paymentDueBy     = successes.collect(getDueBy).min
    val agentReference   = userAnswers.get(AgentReferencePage).flatMap(_.agentReference)

    if failures.isEmpty then
      SubmissionCreateResponseSuccess(submissionId, utrn, chargeReferences, taxDue, paymentDueBy, agentReference, successes, Some(LocalDate.now(DateTimeFormats.ukZoneId)))
    else
      SubmissionCreateResponsePartialFailure(submissionId, chargeReferences, failedRecords, taxDue, paymentDueBy, agentReference)
  }

  private def logRejection(userAnswers: UserAnswers, failures: Seq[StcChargeFailure]): Unit = {
    val codes = failures.map(_.errorCode).distinct
    val summary = s"Submission ${userAnswers.submissionId} was rejected with error code(s) ${codes.mkString(", ")}"
    if codes.forall(c => validationErrorCodes.contains(c) || knownSystemFailureCodes.contains(c)) then logger.warn(summary)
    else logger.error(s"$summary, which is not a code we expect")
  }

  private val getStcChargeFailure: PartialFunction[StcCharge, StcChargeFailure] = {
    case c: StcChargeFailure => c
  }

  private val getStcChargeSuccess: PartialFunction[StcCharge, StcChargeSuccess] = {
    case c: StcChargeSuccess => c
  }

  private val getDueBy: PartialFunction[StcCharge, LocalDate] = {
    case c: StcChargeSuccess => LocalDate.parse(c.chargeDueDate, formatter)
  }

  // ToDo: We do not currently have the information to create a declaration.
  // Single and bulk SH03 store the role under different keys, so the caller says which page to read it from.
  private def createDeclaration(userAnswers: UserAnswers, rolePage: QuestionPage[RoleAtPurchasingCompany] = RoleAtPurchasingCompanyPage): SingleTransferDeclaration = {
    val role = userAnswers.get(rolePage)
    SingleTransferDeclaration(
      role.map(_.role).flatMap(DeclarationRole.fromString),
      role.flatMap(_.uksOrgan),
      "John Bull",
      "10 High Street",
      Some("Bolton"),
      None,
      None,
      "BL2 5TT",
      "UK",
      None,
      true
    )
  }

  private def submitBatchTransfer(subscriptionId: SubscriptionId, userAnswers: UserAnswers, etmpPayload: SubmissionBatchPayload)(implicit hc: HeaderCarrier): Future[SubmissionCreateResponse] =
    etmpSubmissionsClient
      .submitBatchTransfer(subscriptionId, userAnswers.submissionId, etmpPayload)
      .map(toSubmissionCreateResponse(userAnswers))

  override def getTransaction(subscriptionId: SubscriptionId, utrn: String)
                             (implicit hc: HeaderCarrier): Future[GetTransactionResult] =
    etmpSubmissionsClient.getTransaction(subscriptionId, utrn).andThen {
      case Success(GetTransactionResult.StcIdNotFound) => logger.warn(s"Transaction $utrn not found: STC ID does not exist")
      case Success(GetTransactionResult.UtrnNotFound)  => logger.warn(s"Transaction $utrn not found: UTRN not found")
    }

  def getSubmissionDataStf(userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Option[(SingleTransferRequest, StfTransaction)] = {
    userAnswers.get(StfTransaction).map { stfSingleReq =>
      val stfRequest = UserAnswersTransforms.toStfRequest(stfSingleReq, affinityData, reliefs)
      (stfRequest, stfSingleReq)
    }
  }

  def getSubmissionDataSh03(userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief]): Option[(SingleTransferDeclaration, SingleTransferRequest)] = {
    userAnswers.get(Sh03Transaction).map { sh03SingleReq =>
      val sh03Request = UserAnswersTransforms.toSh03Request(sh03SingleReq, affinityData, reliefs)
      val declaration = createDeclaration(userAnswers)
      (declaration, sh03Request)
    }
  }

  def getBulkSubmissionDataStf(rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
    : Seq[SingleTransferRequest] = {
    val agentReference = getAgentReference(userAnswers)
    rows.map(r => RowTransforms.fromValidatedStcRowToStfRequest(r.parsedRow, affinityData, reliefs, agentReference))
  }

  def getBulkSubmissionDataSh03(rows: Seq[ValidatedStcRow], userAnswers: UserAnswers, affinityData: AffinityData, reliefs: Seq[Relief])
    : Option[(SingleTransferDeclaration, Seq[SingleTransferRequest])] = {
    getCompanyDetails(userAnswers).map { companyDetails =>
      val agentReference = getAgentReference(userAnswers)
      val sh03Requests =
        rows.map(r => RowTransforms.fromValidatedStcRowToSh03Request(companyDetails)(r.parsedRow, affinityData, reliefs, agentReference))
      val declaration = createDeclaration(userAnswers, BulkRoleAtPurchasingCompanyPage)
      (declaration, sh03Requests)
    }
  }
