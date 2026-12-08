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
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{FailedSubmission, ProcessingStatus}
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.Status.*
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.ProcessingStatusRepository
import uk.gov.hmrc.securitiestransferchargefrontend.services.BulkStatusServiceImpl

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class BulkStatusServiceSpec extends AnyFreeSpec with Matchers with MockitoSugar with ScalaFutures {

  private val group = GroupIdentifier("group-1")

  trait Setup {
    val mockRepository: ProcessingStatusRepository = mock[ProcessingStatusRepository]
    val service = new BulkStatusServiceImpl(mockRepository)
  }

  "markAsPartiallyFailed" - {
    "must store the failed rows and the total number of transfers" in new Setup {
      val failures = Map(3 -> "001: invalid row")
      when(mockRepository.update(any(), any(), any(), any())).thenReturn(Future.unit)

      service.markAsPartiallyFailed(group, SubmissionId("STT-000000001"), failures, 10).futureValue

      verify(mockRepository).update(eqTo(group), eqTo(SubmissionId("STT-000000001")), eqTo(PartiallyFailed(failures)), eqTo(Some(10)))
    }
  }

  "markAsFailed" - {
    "must store the total number of transfers" in new Setup {
      when(mockRepository.update(any(), any(), any(), any())).thenReturn(Future.unit)

      service.markAsFailed(group, SubmissionId("STT-000000001"), 4).futureValue

      verify(mockRepository).update(eqTo(group), eqTo(SubmissionId("STT-000000001")), eqTo(Failed), eqTo(Some(4)))
    }
  }

  "getPartiallyFailedSubmissions" - {

    "must return each partially failed submission with the number of failed transfers out of the total" in new Setup {
      when(mockRepository.findByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-000000001"), PartiallyFailed(Map(3 -> "a", 4 -> "b")), Some(10)),
        ProcessingStatus(group, SubmissionId("STT-000000002"), PartiallyFailed(Map(5 -> "c")), Some(2))
      )))

      service.getPartiallyFailedSubmissions(group).futureValue mustBe Seq(
        FailedSubmission(SubmissionId("STT-000000001"), 2, 10),
        FailedSubmission(SubmissionId("STT-000000002"), 1, 2)
      )
    }

    "must leave out submissions that are processing or totally failed" in new Setup {
      when(mockRepository.findByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-000000001"), Processing),
        ProcessingStatus(group, SubmissionId("STT-000000002"), Failed, Some(3))
      )))

      service.getPartiallyFailedSubmissions(group).futureValue mustBe empty
    }

    "must leave out partially failed submissions stored without a total" in new Setup {
      when(mockRepository.findByGroup(group)).thenReturn(Future.successful(Seq(
        ProcessingStatus(group, SubmissionId("STT-000000001"), PartiallyFailed(Map(3 -> "a")))
      )))

      service.getPartiallyFailedSubmissions(group).futureValue mustBe empty
    }

    "must return nothing when the group has no stored submissions" in new Setup {
      when(mockRepository.findByGroup(group)).thenReturn(Future.successful(Seq.empty))

      service.getPartiallyFailedSubmissions(group).futureValue mustBe empty
    }
  }
}
