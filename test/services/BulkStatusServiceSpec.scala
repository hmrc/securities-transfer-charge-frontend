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

package services

import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.mockito.MockitoSugar
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{FailedSubmission, ProcessingStatus}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.{Failed, PartiallyFailed}
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.BulkStatusServiceImpl

import java.time.Instant
import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class BulkStatusServiceSpec extends AnyFreeSpec with Matchers with MockitoSugar with ScalaFutures {

  private val group = GroupIdentifier("group-1")

  private def failed(id: String, rows: Option[Int], uploadedAt: Instant, journeyType: Option[JourneyType] = Some(JourneyType.STF)) =
    ProcessingStatus(group, SubmissionId(id), Failed, uploadedAt, Some(s"$id.xlsx"), rows, journeyType)

  "getFailedSubmissions" - {

    "must list each failed submission, oldest first, with every transfer counted as failed" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        failed("STT-2", Some(3), Instant.parse("2026-12-02T10:00:00Z"), Some(JourneyType.SH03)),
        failed("STT-1", Some(10), Instant.parse("2026-12-01T10:00:00Z"))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue mustBe Seq(
        FailedSubmission(SubmissionId("STT-1"), JourneyType.STF, failedTransfers = 10, totalTransfers = 10, fileName = Some("STT-1.xlsx")),
        FailedSubmission(SubmissionId("STT-2"), JourneyType.SH03, failedTransfers = 3, totalTransfers = 3, fileName = Some("STT-2.xlsx"))
      )
    }

    "must leave out failed submissions saved without a number of rows" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        failed("STT-1", None, Instant.parse("2026-12-01T10:00:00Z"))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue mustBe Seq.empty
    }

    "must include the file name" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        failed("STT-1", Some(4), Instant.parse("2026-12-01T10:00:00Z"))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue.map(_.fileName) mustBe Seq(Some("STT-1.xlsx"))
    }

    "must leave out failed submissions saved without a journey type" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        failed("STT-1", Some(4), Instant.parse("2026-12-01T10:00:00Z"), journeyType = None)
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue mustBe Seq.empty
    }

    "must count only the rejected rows as failed for a partial failure" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-1"), PartiallyFailed(Map(3 -> "a", 5 -> "b")), Instant.parse("2026-12-01T10:00:00Z"),
          Some("STT-1.xlsx"), Some(30), Some(JourneyType.STF))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue mustBe Seq(
        FailedSubmission(SubmissionId("STT-1"), JourneyType.STF, failedTransfers = 2, totalTransfers = 30,
          fileName = Some("STT-1.xlsx"), isPartialFailure = true)
      )
    }

    "must list partial and total failures together, oldest first" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-2"), PartiallyFailed(Map(3 -> "a")), Instant.parse("2026-12-02T10:00:00Z"),
          None, Some(2), Some(JourneyType.STF)),
        failed("STT-1", Some(4), Instant.parse("2026-12-01T10:00:00Z"))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue.map(f => (f.submissionId.value, f.isPartialFailure)) mustBe
        Seq("STT-1" -> false, "STT-2" -> true)
    }

    "must leave out partial failures saved without a number of rows" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailedByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-1"), PartiallyFailed(Map(3 -> "a")), Instant.parse("2026-12-01T10:00:00Z"))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmissions(group).futureValue mustBe Seq.empty
    }
  }

  "markAsPartiallyFailed" - {
    "must store the failed rows, file name, number of rows and journey type" in {
      val repository = mock[ProcessingStatusRepository]
      val failures = Map(3 -> "001: invalid row")
      when(repository.update(any(), any(), any(), any(), any(), any())).thenReturn(Future.unit)

      new BulkStatusServiceImpl(repository)
        .markAsPartiallyFailed(group, SubmissionId("STT-1"), failures, JourneyType.SH03, Some("file.xlsx"), 10).futureValue

      verify(repository).update(eqTo(group), eqTo(SubmissionId("STT-1")), eqTo(PartiallyFailed(failures)),
        eqTo(Some("file.xlsx")), eqTo(Some(10)), eqTo(Some(JourneyType.SH03)))
    }
  }

  "getFailedSubmission" - {

    "must return the failed submission for the group" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailed(group, SubmissionId("STT-1"))).thenReturn(Future.successful(Some(
        failed("STT-1", Some(4), Instant.parse("2026-12-01T10:00:00Z"), Some(JourneyType.SH03))
      )))

      new BulkStatusServiceImpl(repository).getFailedSubmission(group, SubmissionId("STT-1")).futureValue mustBe
        Some(FailedSubmission(SubmissionId("STT-1"), JourneyType.SH03, failedTransfers = 4, totalTransfers = 4, fileName = Some("STT-1.xlsx")))
    }

    "must return None when the group has no failure for the submission" in {
      val repository = mock[ProcessingStatusRepository]
      when(repository.findFailed(group, SubmissionId("STT-1"))).thenReturn(Future.successful(None))

      new BulkStatusServiceImpl(repository).getFailedSubmission(group, SubmissionId("STT-1")).futureValue mustBe None
    }
  }

  "getPartiallyFailed" - {
    "must return the stored partial failure for the submission" in {
      val repository = mock[ProcessingStatusRepository]
      val stored = ProcessingStatus(group, SubmissionId("STT-1"), PartiallyFailed(Map(3 -> "a")), Instant.parse("2026-12-01T10:00:00Z"),
        Some("file.xlsx"), Some(10), Some(JourneyType.SH03))
      when(repository.findPartiallyFailed(group, SubmissionId("STT-1"))).thenReturn(Future.successful(Some(stored)))

      new BulkStatusServiceImpl(repository).getPartiallyFailed(group, SubmissionId("STT-1")).futureValue mustBe Some(stored)
    }
  }
}
