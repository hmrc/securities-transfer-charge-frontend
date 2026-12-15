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

import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{FailedSubmission, ProcessingStatus, RowToFailureMap, Status}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.*
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

trait BulkStatusService {
  def getStatus(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]]
  def markAsProcessing(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Unit]
  def markAsSuccessful(submissionId: SubmissionId): Future[Unit]
  def markAsFailed(groupId: GroupIdentifier, submissionId: SubmissionId, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit]
  def markAsPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId, failures: RowToFailureMap, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit]
  def getFailedSubmissions(groupId: GroupIdentifier): Future[Seq[FailedSubmission]]
  def getFailedSubmission(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[FailedSubmission]]
  def getPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]]
}

final class BulkStatusServiceImpl @Inject() 
  (processingStatusRepository: ProcessingStatusRepository)(implicit ec: ExecutionContext) extends BulkStatusService {

  override def getStatus(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]] =
    processingStatusRepository.findBySubmissionId(groupId, submissionId)

  override def markAsProcessing(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Unit] =
    processingStatusRepository.insert(groupId, submissionId, Processing)

  override def markAsSuccessful(submissionId: SubmissionId): Future[Unit] =
    processingStatusRepository.delete(submissionId)

  override def markAsFailed(groupId: GroupIdentifier, submissionId: SubmissionId, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit] =
    processingStatusRepository.update(groupId, submissionId, Failed, fileName, Some(numberOfRows), Some(journeyType))

  override def markAsPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId, failures: RowToFailureMap, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit] =
    processingStatusRepository.update(groupId, submissionId, PartiallyFailed(failures), fileName, Some(numberOfRows), Some(journeyType))

  override def getFailedSubmissions(groupId: GroupIdentifier): Future[Seq[FailedSubmission]] =
    processingStatusRepository.findFailedByGroup(groupId).map(_.sortBy(_.uploadedAt).flatMap(toFailedSubmission))

  override def getFailedSubmission(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[FailedSubmission]] =
    processingStatusRepository.findFailed(groupId, submissionId).map(_.flatMap(toFailedSubmission))

  override def getPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]] =
    processingStatusRepository.findPartiallyFailed(groupId, submissionId)

  // Records stored without the number of rows or journey type cannot be shown, so they are left out.
  private def toFailedSubmission(status: ProcessingStatus): Option[FailedSubmission] =
    for {
      rows        <- status.numberOfRows
      journeyType <- status.journeyType
      failed      <- failedTransfers(status.status, rows)
    } yield FailedSubmission(
      status.submissionId,
      journeyType,
      failedTransfers = failed,
      totalTransfers = rows,
      fileName = status.fileName,
      isPartialFailure = status.status != Failed
    )

  private def failedTransfers(status: Status, rows: Int): Option[Int] =
    status match {
      case Failed                      => Some(rows)
      case PartiallyFailed(rowFailures) => Some(rowFailures.size)
      case Processing                  => None
    }
}

