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
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.clients.{ReliefsUnavailableException, SaveAndReturnClient}
import uk.gov.hmrc.securitiestransferchargefrontend.clients.registration.Subscription
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.{StcDataRequest, UniqueIdentifier}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.TransferType.*
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{CredentialId, GroupIdentifier, SubmissionId, SubscriptionId, TransferType}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, Relief, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.JourneyStatus.{SubmissionFailure, SubmissionSuccess}
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.{AuditModel, AuditType, SH03PostSubmissionAuditModelBuilder, STFPostSubmissionAuditModelBuilder}
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.HowToNotifyAboutShareBuyback
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.{Address, HowToNotifyAboutSecuritiesTransfer}
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.ValidatedStcRow
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{AffinityData, Agent, Individual, Organisation}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{SingleTransferDeclaration, SingleTransferRequest, StcChargeSuccess}
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{CyaHtmlRepository, ParsedStcRowsRepository, TransactionResponseRepository, UpscanJourneyRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.TransactionSubmissionService.*
import uk.gov.hmrc.securitiestransferchargefrontend.utils.HeaderCarrierCreator
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.*

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

enum SingleSubmissionOutcome:
  case Submitted, SystemFailure, ValidationFailure

trait TransactionSubmissionService:
  def submitSingleStf(implicit request: StcDataRequest[?]): Future[SingleSubmissionOutcome]
  def submitSingleSh03(implicit request: StcDataRequest[?]): Future[SingleSubmissionOutcome]
  def submitBulkStf(rows: Seq[ValidatedStcRow], fileName: String)(using request: StcDataRequest[?]): Future[Boolean]
  def submitBulkSh03(rows: Seq[ValidatedStcRow], fileName: String)(using request: StcDataRequest[?]): Future[Boolean]

final class TransactionSubmissionServiceImpl @Inject()(
  headerCarrierCreator          : HeaderCarrierCreator,
  etmpSubmissionService         : EtmpSubmissionService,
  saveAndReturnClient           : SaveAndReturnClient,
  nrsService                    : NrsService,
  cyaHtmlRepository             : CyaHtmlRepository,
  transactionResponseRepository : TransactionResponseRepository,
  bulkStatusService             : BulkStatusService,
  subscriptionService           : SubscriptionService,
  auditService                  : AuditService,
  upscanJourneyRepository       : UpscanJourneyRepository,
  checksumService               : ChecksumService,
  reliefsService                : ReliefsService,
  parsedStcRowsRepository       : ParsedStcRowsRepository)(
  implicit ec                   : ExecutionContext
) extends TransactionSubmissionService with Logging {

  override def submitSingleStf(using request: StcDataRequest[?]): Future[SingleSubmissionOutcome] =
    submitSingle(STF)

  override def submitSingleSh03(using request: StcDataRequest[?]): Future[SingleSubmissionOutcome] =
    submitSingle(SH03)

  private def submitSingle(transferType: TransferType)(using request: StcDataRequest[?]): Future[SingleSubmissionOutcome] = {
    implicit val hc: HeaderCarrier = headerCarrierCreator.create(request)
    val submissionId = request.userAnswers.submissionId
    val submit = submitFunctionFor(transferType)
    val attempt = for {
      subscription <- subscriptionService.getSubscription(request.request.subscriptionId)
      affinityData = getAffinityData(subscription)(request.request.affinityGroup)
      reliefs <- reliefsFor(submissionId)
      response <- reliefs.fold(submissionFailure) { reliefs =>
        submit(
          request.request.subscriptionId,
          request.userAnswers,
          affinityData,
          reliefs
        )
      }
    } yield (response, affinityData, reliefs)

    // Anything that goes wrong getting a response (subscription, reliefs or ETMP itself, e.g. a 5xx) is a system failure.
    // The handlers below stay outside the recover so that a problem in them is never reported as a failed submission.
    attempt.map(Option(_)).recover { case NonFatal(e) =>
      logger.warn(s"Submitting ${transferType.toString} $submissionId failed", e)
      None
    }.map {
      case Some((response, affinityData, reliefs)) =>
        response.fold(
          onSuccess        = handleSingleSuccess(transferType, affinityData, reliefs.getOrElse(Seq.empty)),
          onPartialFailure = handleSinglePartialFailure(transferType),
          onFailure        = handleSingleFailure(transferType, submissionId)
        )
        response match {
          case _: SubmissionCreateResponseSuccess        => SingleSubmissionOutcome.Submitted
          case SubmissionCreateResponseValidationFailure => SingleSubmissionOutcome.ValidationFailure
          case _                                         => SingleSubmissionOutcome.SystemFailure
        }
      case None =>
        handleSingleFailure(transferType, submissionId)
        SingleSubmissionOutcome.SystemFailure
    }
  }

  override def submitBulkStf(rows: Seq[ValidatedStcRow], fileName: String)(using request: StcDataRequest[?]): Future[Boolean] = {
    submitBulk(STF, rows, fileName)
  }

  override def submitBulkSh03(rows: Seq[ValidatedStcRow], fileName: String)(using request: StcDataRequest[?]): Future[Boolean] =
    submitBulk(SH03, rows, fileName)

  // fileName is the name of the uploaded file, from its parsed rows. Unlike the upload record, these are kept as long as the draft.
  private def submitBulk(transferType: TransferType, rows: Seq[ValidatedStcRow], fileName: String)(using request: StcDataRequest[?]): Future[Boolean] = {
    implicit val hc: HeaderCarrier = headerCarrierCreator.create(request)
    val submissionId = request.userAnswers.submissionId
    val submit = bulkSubmitFunctionFor(transferType)
    val group = GroupIdentifier(request.request.groupIdentifier)
    for {
      _ <- bulkStatusService.markAsProcessing(group, submissionId)
      subscription <- subscriptionService.getSubscription(request.request.subscriptionId)
      affinityData = getAffinityData(subscription)(request.request.affinityGroup)
      reliefs <- reliefsFor(submissionId)
      response <- reliefs.fold(submissionFailure) { reliefs =>
        submit(
          request.request.subscriptionId,
          rows,
          request.userAnswers,
          affinityData,
          reliefs
        )
      }

      _ = response.fold(
        onSuccess        = handleBulkSuccess(transferType, affinityData, rows, reliefs.getOrElse(Seq.empty)),
        onPartialFailure = pf => handleBulkPartialFailure(pf, Some(fileName), rows.size),
        onFailure        = handleBulkFailure(transferType, submissionId, Some(fileName), rows.size)
      )
      _ <- if (response.hasAcceptedTransfers) storeUploadedFileChecksum(group) else Future.unit
    } yield response.isSuccessful
  }

  private val submissionFailure: Future[SubmissionCreateResponse] = Future.successful(SubmissionCreateResponseFailure)

  private val maxTransfersPerBatch = 100

  // The relief percentage submitted comes from the list of reliefs, so without it nothing is sent. The same list is
  // used for the post-submission audit data, so it is only fetched once per submission.
  private def reliefsFor(submissionId: SubmissionId)(implicit hc: HeaderCarrier): Future[Option[Seq[Relief]]] =
    reliefsService.getReliefs().map(Option(_)).recover {
      case e: ReliefsUnavailableException =>
        logger.warn(s"Not submitting $submissionId: the reliefs are unavailable", e)
        None
    }

  private type SubmitFunction = (SubscriptionId, UserAnswers, AffinityData, Seq[Relief]) => Future[SubmissionCreateResponse]

  private val submitFunctionFor: TransferType => HeaderCarrier ?=> SubmitFunction = {
    case STF   => etmpSubmissionService.submitSingleStf
    case SH03  => etmpSubmissionService.submitSingleSh03
    case Other => throw new NotImplementedError("Transaction type Other is not supported.")
  }

  private type BulkSubmitFunction = (SubscriptionId, Seq[ValidatedStcRow], UserAnswers, AffinityData, Seq[Relief]) => Future[SubmissionCreateResponse]

  private val bulkSubmitFunctionFor: TransferType => HeaderCarrier ?=> BulkSubmitFunction = {
    case STF   => etmpSubmissionService.submitBulkStf
    case SH03  => etmpSubmissionService.submitBulkSH03
    case Other => throw new NotImplementedError("Transaction type Other is not supported.")
  }

  private val extractComponentsFrom: StcDataRequest[?] => (SubscriptionId, AffinityGroup, CredentialId) = req => (
    req.request.subscriptionId,
    req.request.affinityGroup,
    req.request.credentialId
  )

  private def handleSingleSuccess(transferType: TransferType, affinityData: AffinityData, reliefs: Seq[Relief])(successResponse: SubmissionCreateResponseSuccess)
                                 (implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    val (subscriptionId, affinityGroup, credentialId) = extractComponentsFrom(request)
    val submissionId = successResponse.submissionId
    logger.info(s"Successful response from ETMP for ${transferType.toString} submission ${submissionId}")
    auditService.audit(AuditModel(SubmissionSuccess, subscriptionId, affinityGroup, credentialId, Some(submissionId), AuditType.fromTransferType(transferType)))
    transactionResponseRepository.store(submissionId, successResponse)
    saveAndReturnClient.deleteDraft(submissionId)
    sendSingleSubmissionDataToNRS(submissionId, successResponse.utrn)
    sendSubmissionDataToAudit(transferType, affinityData, successResponse, reliefs)
  }

  private def handleSinglePartialFailure(transferType: TransferType)(pf: SubmissionCreateResponsePartialFailure): Unit = {
    logger.warn(s"Unexpected partial failure response for ${transferType.toString} submission ${pf.submissionId}: $pf")
  }

  private def handleSingleFailure(transferType: TransferType, submissionId: SubmissionId)(implicit request: StcDataRequest[?], headerCarrier: HeaderCarrier): Unit = {
    logger.warn(s"Failure response from ETMP for ${transferType.toString} submission $submissionId")
    val (subscriptionId, affinityGroup, credentialId) = extractComponentsFrom(request)
    auditService.audit(AuditModel(SubmissionFailure, subscriptionId, affinityGroup, credentialId, Some(request.userAnswers.submissionId), AuditType.fromTransferType(transferType)))
  }

  private def sendSingleSubmissionDataToNRS(submissionId: SubmissionId, utrn: String)
                                           (implicit request: StcDataRequest[?], hc: HeaderCarrier): Future[Unit] = {
    cyaHtmlRepository
      .retrieve(submissionId)
      .map {
        case Some(data) => nrsService.singleSubmissionNotableEvent(data, utrn)
        case None       => logger.warn(s"Nothing to send to NRS for submission $submissionId - no data in CYA repository.")
      }
  }

  private def storeUploadedFileChecksum(group: GroupIdentifier)(using request: StcDataRequest[?]): Future[Unit] = {
    val submissionId = request.userAnswers.submissionId
    uploadedFileChecksum
      .flatMap {
        case Some(checksum) => checksumService.storeHash(group, checksum)
        case None           => Future.successful(logger.warn(s"No checksum stored for bulk submission $submissionId - upload details not found."))
      }
      .recover { case NonFatal(e) =>
        logger.warn(s"Failed to store the checksum of the uploaded file for bulk submission $submissionId", e)
      }
  }

  private def uploadedFileChecksum(using request: StcDataRequest[?]): Future[Option[String]] =
    request.userAnswers.fileUploadReference match {
      case Some(reference) => upscanJourneyRepository.find(reference).map(_.flatMap(_.uploadDetails).map(_.checksum))
      case None            => Future.successful(None)
    }

  private def handleBulkSuccess(transferType: TransferType, affinityData: AffinityData, rows: Seq[ValidatedStcRow], reliefs: Seq[Relief])
                               (successResponse: SubmissionCreateResponseSuccess)
                               (implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    val (subscriptionId, affinityGroup, credentialId) = extractComponentsFrom(request)
    val submissionId = successResponse.submissionId
    logger.info(s"Successful response from ETMP for ${transferType.toString} bulk submission ${submissionId}")
    bulkStatusService.markAsSuccessful(submissionId)
    // The STF confirmation page is built from the stored response, the same as for a single submission.
    transactionResponseRepository.store(submissionId, successResponse)
    auditService.audit(AuditModel(SubmissionSuccess, subscriptionId, affinityGroup, credentialId, Some(submissionId), AuditType.fromTransferType(transferType)))
    saveAndReturnClient.deleteDraft(submissionId)
    sendBulkSubmissionDataToNRS(submissionId,successResponse.utrn)
    sendBulkSubmissionDataToAudit(transferType, affinityData, rows, successResponse, reliefs)
  }

  private def sendBulkSubmissionDataToNRS(submissionId: SubmissionId, utrn: String)(using request: StcDataRequest[?], hc: HeaderCarrier): Future[Unit] =
    request.userAnswers.fileUploadReference match {
      case None =>
        logMissingBulkSubmissionData(submissionId, "file upload reference not found")
      case Some(reference) =>
        cyaHtmlRepository.retrieve(submissionId).flatMap {
          case None =>
            logMissingBulkSubmissionData(submissionId, s"Cya html data not found for submissionId $submissionId")
          case Some(html) =>
            upscanJourneyRepository.find(reference).flatMap {
              case Some(fileUpload) => nrsService.bulkSubmissionNotableEvent(html, utrn, submissionId, fileUpload)
              case None             => logMissingBulkSubmissionData(submissionId, s"Upscan file upload not found for reference $reference")
            }
        }
    }

  private def logMissingBulkSubmissionData(submissionId: SubmissionId, message: String): Future[Unit] = {
    logger.warn(s"Unable to send bulk submission $submissionId to NRS: $message")
    Future.successful(())
  }

  // The accepted transfers are submitted, so the draft is deleted for STF and SH03 alike: the submission shows in
  // the recent submissions table with its submitted status, not as a draft. Only a total SH03 failure keeps its draft.
  private def handleBulkPartialFailure(pf: SubmissionCreateResponsePartialFailure, fileName: Option[String], numberOfRows: Int)
                                      (using req: StcDataRequest[?], hc: HeaderCarrier): Future[Unit] = {
    val submissionId = pf.submissionId
    val journeyType = req.userAnswers.journeyType
    logger.warn(s"Partial failure for ${journeyType.value} bulk submission $submissionId - errors stored in bulk service status repository.")
    val group = GroupIdentifier(req.request.groupIdentifier)
    for {
      _ <- bulkStatusService.markAsPartiallyFailed(group, submissionId, pf.failedRecords, journeyType, fileName, numberOfRows)
      _ <- deleteDraftAfterFailure(submissionId)
    } yield ()
  }

  private def handleBulkFailure(transferType: TransferType, submissionId: SubmissionId, fileName: Option[String], numberOfRows: Int)
                               (using req: StcDataRequest[?], hc: HeaderCarrier): Future[Unit] = {
    val journeyType = req.userAnswers.journeyType
    logger.warn(s"Submission failure for ${journeyType.value} bulk submission ${submissionId}")
    auditBulkSubmissionFailure(transferType, submissionId)
    val group = GroupIdentifier(req.request.groupIdentifier)
    for {
      _ <- bulkStatusService.markAsFailed(group, submissionId, journeyType, fileName, numberOfRows)
      _ <- cleanUpAfterFailure(journeyType, req.userAnswers)
    } yield ()
  }

  private def auditBulkSubmissionFailure(transferType: TransferType, submissionId: SubmissionId)
                                        (using request: StcDataRequest[?], hc: HeaderCarrier): Unit = {
    val (subscriptionId, affinityGroup, credentialId) = extractComponentsFrom(request)
    auditService.audit(AuditModel(SubmissionFailure, subscriptionId, affinityGroup, credentialId, Some(submissionId), AuditType.fromTransferType(transferType)))
  }

  private def cleanUpAfterFailure(journeyType: JourneyType, userAnswers: UserAnswers)(implicit hc: HeaderCarrier): Future[Unit] =
    journeyType match {
      case JourneyType.STF  => deleteDraftAfterFailure(userAnswers.submissionId)
      case JourneyType.SH03 => discardUploadedFile(userAnswers)
    }

  // Total STF failures and all partial failures: so it doesn't appear as a draft on the recentSubmission page
  private def deleteDraftAfterFailure(submissionId: SubmissionId)(implicit hc: HeaderCarrier): Future[Unit] =
    saveAndReturnClient.deleteDraft(submissionId).recover { case NonFatal(_) => () }

  // SH03 only: remove the file reference from userAnswers and delete the parsed rows
  private def discardUploadedFile(userAnswers: UserAnswers)(implicit hc: HeaderCarrier): Future[Unit] =
    for {
      _ <- saveWithoutFileReference(userAnswers)
      _ <- userAnswers.fileUploadReference.fold(Future.unit)(deleteParsedRows)
    } yield ()

  private def saveWithoutFileReference(userAnswers: UserAnswers)(implicit hc: HeaderCarrier): Future[Unit] =
    saveAndReturnClient.save(userAnswers.clearFileUploadReference())
      .recover { case NonFatal(e) =>
        logger.warn(s"Failed to save submission ${userAnswers.submissionId} without its file reference", e)
      }

  private def deleteParsedRows(reference: String): Future[Unit] =
    parsedStcRowsRepository.delete(reference).recover { case NonFatal(e) =>
      logger.warn(s"Failed to delete the parsed rows for file reference $reference", e)
    }

  private def sendSubmissionDataToAudit(
    transferType: TransferType,
    affinityData: AffinityData,
    successResponse: SubmissionCreateResponseSuccess,
    reliefs: Seq[Relief]
  )(implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    transferType match {
      case STF =>
        etmpSubmissionService.getSubmissionDataStf(request.userAnswers, affinityData, reliefs).foreach {
          case (stfRequest, stfTransaction) =>
            sendAuditSTF(Seq(stfRequest -> stfTransaction.purchasingShares), successResponse.charges, HowToNotifyAboutSecuritiesTransfer.OneAtATime)
        }
      case SH03 =>
        etmpSubmissionService.getSubmissionDataSh03(request.userAnswers, affinityData, reliefs).foreach {
          case (declaration, sh03Request) =>
            sendAuditSH03(Seq(sh03Request), successResponse.charges, declaration, HowToNotifyAboutShareBuyback.OneAtATime)
        }
      case _ => ()
    }
  }

  private def sendBulkSubmissionDataToAudit(
    transferType: TransferType,
    affinityData: AffinityData,
    rows: Seq[ValidatedStcRow],
    successResponse: SubmissionCreateResponseSuccess,
    reliefs: Seq[Relief]
  )(implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    transferType match {
      case STF =>
        val stfRequests = etmpSubmissionService.getBulkSubmissionDataStf(rows, request.userAnswers, affinityData, reliefs)
        val transfers = rows.zip(stfRequests).map((row, stfRequest) => stfRequest -> row.parsedRow.purchasingShares.contains(true))
        sendAuditSTF(transfers, successResponse.charges, HowToNotifyAboutSecuritiesTransfer.MoreThanOneAtATime)
      case SH03 =>
        etmpSubmissionService.getBulkSubmissionDataSh03(rows, request.userAnswers, affinityData, reliefs).foreach {
          case (declaration, sh03Requests) =>
            sendAuditSH03(sh03Requests, successResponse.charges, declaration, HowToNotifyAboutShareBuyback.MoreThanOneAtATime)
        }
      case _ => ()
    }
  }

  private def sendAuditSTF(
    transfers: Seq[(SingleTransferRequest, Boolean)],
    charges: Seq[StcChargeSuccess],
    transferMethod: HowToNotifyAboutSecuritiesTransfer
  )(implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    val agentDetails = transfers.headOption.flatMap(_._1.agentDetails)
    val batches = transfers.grouped(maxTransfersPerBatch).toSeq

    batches.zipWithIndex.foreach { case (batch, batchIndex) =>
      val auditModel = STFPostSubmissionAuditModelBuilder.buildSubmissionAuditModel(
        agentDetails = agentDetails,
        transfers = batch,
        charges = charges,
        transferMethod = transferMethod,
        request = request,
        totalBatches = batches.size,
        totalTransfers = transfers.size,
        currentBatch = batchIndex + 1,
        batchStartIndex = batchIndex * maxTransfersPerBatch
      )

      auditService.audit(auditModel)
    }
  }

  private def sendAuditSH03(
    sh03Requests: Seq[SingleTransferRequest],
    charges: Seq[StcChargeSuccess],
    declaration: SingleTransferDeclaration,
    transferMethod: HowToNotifyAboutShareBuyback
  )(implicit hc: HeaderCarrier, request: StcDataRequest[?]): Unit = {
    val agentDetails = sh03Requests.headOption.flatMap(_.agentDetails)
    val batches = sh03Requests.grouped(maxTransfersPerBatch).toSeq

    batches.zipWithIndex.foreach { case (batch, batchIndex) =>
      val auditModel = SH03PostSubmissionAuditModelBuilder.buildSubmissionAuditModel(
        declaration = declaration,
        agentDetails = agentDetails,
        sh03Requests = batch,
        charges = charges,
        transferMethod = transferMethod,
        request = request,
        totalBatches = batches.size,
        totalTransfers = sh03Requests.size,
        currentBatch = batchIndex + 1,
        batchStartIndex = batchIndex * maxTransfersPerBatch
      )

      auditService.audit(auditModel)
    }
  }
}


object TransactionSubmissionService {
  val clearedUserAnswers: StcDataRequest[?] => UserAnswers = { req =>
    val currentUserAnswers = req.userAnswers
    UserAnswers.empty(currentUserAnswers.userId)(currentUserAnswers.groupIdentifier)(currentUserAnswers.submissionId)(currentUserAnswers.journeyType)
  }

  private[services] def getAffinityData(subscription: Subscription)(affinityGroup: AffinityGroup)(using req: StcDataRequest[?]): AffinityData = affinityGroup match {
    case AffinityGroup.Agent        => getAgentAffinityData(subscription)
    case AffinityGroup.Individual   => getIndividualAffinityData(subscription, getNino(req.request.uniqueIdentifier))
    case AffinityGroup.Organisation => getOrganisationAffinityData(subscription, getUtr(req.request.uniqueIdentifier))
  }

  val getNino: PartialFunction[UniqueIdentifier, String] = {
    case IndividualUniqueIdentifier(nino) => nino
  }

  val getUtr: PartialFunction[UniqueIdentifier, Option[String]] = {
    case OrganisationUniqueIdentifier(utr) => utr
  }
  
  private[services] def getIndividualAffinityData(sub: Subscription, nino: String): AffinityData =
    Individual(
      name = sub.contactName,
      address = Address(
        addressLine1 = sub.addressLine1,
        addressLine2 = sub.addressLine2,
        addressLine3 = sub.addressLine3,
        postcode = sub.postcode,
        countryCode = sub.countryCode
      ),
      email = sub.emailAddress,
      nino = nino
    )

  private[services] def getAgentAffinityData(sub: Subscription): AffinityData =
    Agent(
      name = sub.contactName,
      address = Address(
        addressLine1 = sub.addressLine1,
        addressLine2 = sub.addressLine2,
        addressLine3 = sub.addressLine3,
        postcode = sub.postcode,
        countryCode = sub.countryCode
      ),
      phone = sub.telephoneNumber,
      email = sub.emailAddress
    )

  private[services] def getOrganisationAffinityData(sub: Subscription, maybeUtr: Option[String]): AffinityData =
    Organisation(
      name = sub.contactName,
      address = Address(
        addressLine1 = sub.addressLine1,
        addressLine2 = sub.addressLine2,
        addressLine3 = sub.addressLine3,
        postcode = sub.postcode,
        countryCode = sub.countryCode
      ),
      email = sub.emailAddress,
      utr = maybeUtr
    )
}
