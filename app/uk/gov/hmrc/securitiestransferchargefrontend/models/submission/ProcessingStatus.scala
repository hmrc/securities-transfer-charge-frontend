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

package uk.gov.hmrc.securitiestransferchargefrontend.models.submission

import play.api.libs.json.{Format, Json, OFormat}
import uk.gov.hmrc.mongo.play.json.formats.MongoJavatimeFormats
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}

import java.time.Instant

// totalTransfers is the number of transfers in the bulk upload. It is only stored once processing has failed, so the
// Submissions page can say how many of them need submitting again.
final case class ProcessingStatus(
  groupId: GroupIdentifier,
  submissionId: SubmissionId,
  status: Status,
  totalTransfers: Option[Int] = None,
  uploadedAt: Instant = Instant.now()
)

object ProcessingStatus {
  implicit val instantFormat: Format[Instant] = MongoJavatimeFormats.instantFormat
  implicit val format: OFormat[ProcessingStatus] = Json.format[ProcessingStatus]
}
