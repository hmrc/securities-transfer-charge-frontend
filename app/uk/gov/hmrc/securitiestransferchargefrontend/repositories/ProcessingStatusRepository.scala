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

package uk.gov.hmrc.securitiestransferchargefrontend.repositories

import org.mongodb.scala.bson.conversions.Bson
import org.mongodb.scala.model.*
import uk.gov.hmrc.mongo.MongoComponent
import uk.gov.hmrc.mongo.play.json.PlayMongoRepository
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{ProcessingStatus, Status}

import java.util.concurrent.TimeUnit
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

trait ProcessingStatusRepository:
  def insert(groupId: GroupIdentifier, submissionId: SubmissionId, status: Status): Future[Unit]
  def update(groupId: GroupIdentifier,
             submissionId: SubmissionId,
             status: Status,
             fileName: Option[String] = None,
             numberOfRows: Option[Int] = None,
             journeyType: Option[JourneyType] = None): Future[Unit]
  def delete(submissionId: SubmissionId): Future[Unit]
  def findBySubmissionId(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]]
  def findByGroup(group: GroupIdentifier): Future[Map[SubmissionId, Status]]
  def findFailedByGroup(group: GroupIdentifier): Future[Seq[ProcessingStatus]]
  def findFailed(group: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]]
  def findPartiallyFailed(group: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]]


@Singleton
class ProcessingStatusRepositoryImpl @Inject()(mongoComponent: MongoComponent, appConfig: FrontendAppConfig)(implicit ec: ExecutionContext)
  extends PlayMongoRepository[ProcessingStatus](
    collectionName = "processing-status",
    mongoComponent = mongoComponent,
    domainFormat = ProcessingStatus.format,
    indexes = Seq(
      IndexModel(
        Indexes.ascending("uploadedAt"),
        IndexOptions()
          .name("processing_status_uploadedAt_ttl_idx")
          .expireAfter(appConfig.processingStatusTtl, TimeUnit.DAYS)
      ),
      IndexModel(
        Indexes.ascending("submissionId"),
        IndexOptions().name("processing_status_submissionId_idx")
      )
    )
  )
    with ProcessingStatusRepository {

  private def bySubmissionId(submissionId: SubmissionId): Bson = Filters.equal("submissionId", submissionId.value)
  private def byGroupId(group: GroupIdentifier) = Filters.equal("groupId", group.value)
  private def bySubmissionIdAndGroupId(submissionId: SubmissionId,group: GroupIdentifier) = 
    Filters.and(bySubmissionId(submissionId), byGroupId(group))
    
  override def insert(groupId: GroupIdentifier,submissionId: SubmissionId, status: Status): Future[Unit] = {
    collection
      .insertOne(ProcessingStatus(groupId, submissionId, status))
      .toFuture()
      .map(_ => ())
  }

  override def update(groupId: GroupIdentifier,
                      submissionId: SubmissionId,
                      status: Status,
                      fileName: Option[String] = None,
                      numberOfRows: Option[Int] = None,
                      journeyType: Option[JourneyType] = None): Future[Unit] =
    collection
      .replaceOne(
        bySubmissionId(submissionId),
        ProcessingStatus(groupId, submissionId, status, fileName = fileName, numberOfRows = numberOfRows, journeyType = journeyType)
      )
      .toFuture()
      .map(_ => ())

  override def delete(submissionId: SubmissionId): Future[Unit] =
    collection
      .deleteOne(bySubmissionId(submissionId))
      .toFuture()
      .map(_ => ())

  override def findBySubmissionId(groupId: GroupIdentifier, submissionId: SubmissionId): Future[Option[Status]] =
    collection
      .find(bySubmissionIdAndGroupId(submissionId, groupId))
      .map(_.status)
      .headOption()

  override def findByGroup(group: GroupIdentifier): Future[Map[SubmissionId, Status]] =
    collection
      .find(byGroupId(group))
      .map(s => s.submissionId -> s.status)
      .toFuture()
      .map(_.toMap)

  // Both total and partial failures: Failed is stored as the string "Failed", PartiallyFailed as {"PartiallyFailed": {...}}
  override def findFailedByGroup(group: GroupIdentifier): Future[Seq[ProcessingStatus]] =
    collection
      .find(Filters.and(byGroupId(group), Filters.or(Filters.equal("status", "Failed"), Filters.exists("status.PartiallyFailed"))))
      .toFuture()

  override def findFailed(group: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]] =
    collection
      .find(Filters.and(bySubmissionIdAndGroupId(submissionId, group), Filters.equal("status", "Failed")))
      .headOption()

  override def findPartiallyFailed(group: GroupIdentifier, submissionId: SubmissionId): Future[Option[ProcessingStatus]] =
    collection
      .find(Filters.and(bySubmissionIdAndGroupId(submissionId, group), Filters.exists("status.PartiallyFailed")))
      .headOption()

  def dropCollection(): Future[Unit] =
    collection
      .drop()
      .toFuture()
      .map(_ => ())
}
