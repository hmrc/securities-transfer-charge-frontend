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
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{FailedSubmission, ProcessingStatus, RowToFailureMap, Status}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.*
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

trait BulkStatusService {
  def getStatus(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]]
  def markAsProcessing(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Unit]
  def markAsSuccessful(submissionId: SubmissionId): Future[Unit]
  def markAsFailed(groupId: GroupIdentifier, submissionId: SubmissionId, totalTransfers: Int): Future[Unit]
  def markAsPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId, failures: RowToFailureMap, totalTransfers: Int): Future[Unit]
  def getPartiallyFailedSubmissions(groupId: GroupIdentifier): Future[Seq[FailedSubmission]]
}

final class BulkStatusServiceImpl @Inject() 
  (processingStatusRepository: ProcessingStatusRepository)(implicit ec: ExecutionContext) extends BulkStatusService {

  override def getStatus(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]] =
    processingStatusRepository.findBySubmissionId(groupId, submissionId)

  override def markAsProcessing(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Unit] =
    processingStatusRepository.insert(groupId, submissionId, Processing)

  override def markAsSuccessful(submissionId: SubmissionId): Future[Unit] =
    processingStatusRepository.delete(submissionId)

  override def markAsFailed(groupId: GroupIdentifier, submissionId: SubmissionId, totalTransfers: Int): Future[Unit] =
    processingStatusRepository.update(groupId, submissionId, Failed, Some(totalTransfers))

  override def markAsPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId, failures: RowToFailureMap, totalTransfers: Int): Future[Unit] =
    processingStatusRepository.update(groupId, submissionId, PartiallyFailed(failures), Some(totalTransfers))

  // Records stored before the total was kept have no total, so they cannot be shown.
  override def getPartiallyFailedSubmissions(groupId: GroupIdentifier): Future[Seq[FailedSubmission]] =
    processingStatusRepository.findByGroup(groupId).map(_.collect {
      case ProcessingStatus(_, submissionId, PartiallyFailed(rowFailures), Some(totalTransfers), _) =>
        FailedSubmission(submissionId, rowFailures.size, totalTransfers)
    })
}

