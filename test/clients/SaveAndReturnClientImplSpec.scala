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

package clients


import base.{Fixtures, SpecBase}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatest.matchers.should.Matchers.*
import org.scalatestplus.mockito.MockitoSugar.mock
import uk.gov.hmrc.http.HttpReads.Implicits.*
import uk.gov.hmrc.http.client.{HttpClientV2, RequestBuilder}
import uk.gov.hmrc.http.{HeaderCarrier, HttpResponse, UpstreamErrorResponse}
import uk.gov.hmrc.securitiestransferchargefrontend.clients.SaveAndReturnClientImpl
import uk.gov.hmrc.securitiestransferchargefrontend.config.{FrontendAppConfig, SaveAndReturnRetrievalType}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId, UserId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, UserAnswers, UserAnswersSummary}

import java.net.URL
import java.time.Instant
import scala.concurrent.Future


class SaveAndReturnClientImplSpec extends SpecBase {

  trait TestSetup {

    val mockHttp: HttpClientV2 = mock[HttpClientV2]
    val mockConfig: FrontendAppConfig = mock[FrontendAppConfig]

    val mockRequestBuilder: RequestBuilder = mock[RequestBuilder]

    val baseUrl = "http://localhost:1201/securities-transfer-charge-save-and-return"

    when(mockConfig.saveAndReturnUrl)
      .thenReturn(baseUrl)

    when(mockConfig.saveAndReturnRetrieval)
      .thenReturn(SaveAndReturnRetrievalType.UserAndGroup)

    val client = new SaveAndReturnClientImpl(mockHttp, mockConfig)

    val testUserId: UserId = Fixtures.testInternalId
    val testGroupId: GroupIdentifier = Fixtures.testGroupIdentifier
    val testSubmissionId: SubmissionId = Fixtures.testSubmissionId
    val testUserAnswers: UserAnswers = Fixtures.emptyUserAnswers

    when(mockHttp.post(any[URL])(any[HeaderCarrier]))
      .thenReturn(mockRequestBuilder)

    when(mockHttp.get(any[URL])(any[HeaderCarrier]))
      .thenReturn(mockRequestBuilder)

    when(mockHttp.delete(any[URL])(any[HeaderCarrier]))
      .thenReturn(mockRequestBuilder)

    when(mockRequestBuilder.withBody(any())(any(), any(), any()))
      .thenReturn(mockRequestBuilder)
  }


  "SaveAndReturnClientImpl" - {

    "save" - {

      "returns Unit on successful call" in new TestSetup {
        when(mockRequestBuilder.execute[HttpResponse])
          .thenReturn(Future.successful(HttpResponse(204, "")))

        client.save(testUserAnswers).futureValue shouldBe()
      }


      "fail the future and log an error when the HTTP call fails" in new TestSetup {
        val exception = new RuntimeException("connection failed")

        when(mockRequestBuilder.execute[HttpResponse])
          .thenReturn(Future.failed(exception))

        val result: Future[Unit] = client.save(testUserAnswers)

        result.failed.futureValue mustBe exception
      }
    }

    "retrieve" - {
      "return UserAnswers on successful call" in new TestSetup {


        when(mockRequestBuilder.execute[UserAnswers](any(), any()))
          .thenReturn(Future.successful(testUserAnswers))


        val result: UserAnswers = client.retrieve(testSubmissionId).futureValue

        result mustBe testUserAnswers
      }

      "fail the future and log an error when the HTTP call fails" in new TestSetup {
        val exception = new RuntimeException("connection failed")

        when(mockRequestBuilder.execute[UserAnswers](any(), any()))
          .thenReturn(Future.failed(exception))

        val result: Future[UserAnswers] = client.retrieve(testSubmissionId)

        result.failed.futureValue mustBe exception
      }
    }

    "list" - {
      "return a list of summaries on successful call" in new TestSetup {

        val summaries: List[UserAnswersSummary] =
          List(
            UserAnswersSummary(SubmissionId("123"), None, JourneyType.STF, Instant.now().minusSeconds(300), Instant.now()),
            UserAnswersSummary(SubmissionId("345"), None, JourneyType.SH03, Instant.now().minusSeconds(480), Instant.now().minusSeconds(120))
          )

        when(mockRequestBuilder.execute[List[SubmissionId]](any(), any()))
          .thenReturn(Future.successful(summaries))

        val result = client.getDraftSummaries(testUserId, testGroupId)

        whenReady(result) { r =>
          r mustBe summaries
        }
      }

      "fail the future and log an error when the HTTP call fails" in new TestSetup {
        val exception = new RuntimeException("connection failed")

        when(mockRequestBuilder.execute[List[SubmissionId]](any(), any()))
          .thenReturn(Future.failed(exception))

        val result = client.getDraftSummaries(testUserId, testGroupId)

        result.failed.futureValue mustBe exception
      }
    }

    "deleteDraft" - {

      "return Unit when the draft is deleted" in new TestSetup {
        when(mockRequestBuilder.execute[HttpResponse])
          .thenReturn(Future.successful(HttpResponse(204, "")))

        client.deleteDraft(testSubmissionId).futureValue shouldBe()
      }

      "fail the future with an UpstreamErrorResponse when a non-204 status is returned" in new TestSetup {
        when(mockRequestBuilder.execute[HttpResponse])
          .thenReturn(Future.successful(HttpResponse(500, "")))

        val error = client.deleteDraft(testSubmissionId).failed.futureValue

        error mustBe an[UpstreamErrorResponse]
        error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 500
      }

      "fail the future when the HTTP call fails" in new TestSetup {
        val exception = new RuntimeException("connection failed")

        when(mockRequestBuilder.execute[HttpResponse])
          .thenReturn(Future.failed(exception))

        client.deleteDraft(testSubmissionId).failed.futureValue mustBe exception
      }
    }
  }
}
