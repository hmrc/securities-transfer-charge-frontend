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

package base.stubs

import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{FailedSubmission, ProcessingStatus, RowToFailureMap, Status}
import uk.gov.hmrc.securitiestransferchargefrontend.services.BulkStatusService

import scala.concurrent.Future
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.*

class StubBulkStatusService extends BulkStatusService {

  private val unitF = Future.successful(())

  override def getStatus(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]] =
    Future.successful(Option(Processing))

  override def markAsFailed(groupId: GroupIdentifier, submissionId: SubmissionId, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit] =
    unitF

  override def markAsPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId, failures: RowToFailureMap, journeyType: JourneyType, fileName: Option[String], numberOfRows: Int): Future[Unit] =
    unitF

  override def markAsProcessing(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Unit] =
    unitF

  def markAsSuccessful(submissionId: SubmissionId): Future[Unit] =
    unitF

  override def getFailedSubmissions(groupId: GroupIdentifier): Future[Seq[FailedSubmission]] =
    Future.successful(Seq.empty)

  override def getFailedSubmission(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[FailedSubmission]] =
    Future.successful(None)

  override def getPartiallyFailed(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]] =
    Future.successful(None)

}
