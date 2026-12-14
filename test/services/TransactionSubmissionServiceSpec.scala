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

import base.stubs.StubReliefsService
import base.stubs.StubBulkStatusService
import base.{AuditTestSupport, FileUploadFixtures, Fixtures, SpecBase}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito
import org.mockito.Mockito.*
import org.scalatest.BeforeAndAfterEach
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.{AnyContent, RequestHeader, Session}
import play.twirl.api.HtmlFormat
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.clients.SaveAndReturnClient
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.{IndividualUniqueIdentifier, OrganisationUniqueIdentifier, StcAuthorisedRequest, StcDataRequest}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId, SubscriptionId}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.ValidatedStcRow
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.upscan.FileUpload
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.AffinityData
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{CyaHtmlData, CyaHtmlRepository, ParsedStcRowsRepository, TransactionResponseRepository, UpscanJourneyRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.*
import uk.gov.hmrc.securitiestransferchargefrontend.utils.HeaderCarrierCreator
import uk.gov.hmrc.securitiestransferchargefrontend.models.Relief

import java.time.LocalDate
import scala.concurrent.Future

class TransactionSubmissionServiceSpec extends AnyFreeSpec with Matchers with SpecBase with ScalaFutures with MockitoSugar with BeforeAndAfterEach with AuditTestSupport with FileUploadFixtures:

  trait TestSetup {
    implicit val dataRequest: StcDataRequest[AnyContent] = mock[StcDataRequest[AnyContent]]

    private val unitF = Future.successful(())

    val mockNrsService: NrsService = mock[NrsService]
    when(mockNrsService.singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier]))
      .thenReturn(unitF)

    when(mockNrsService.bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier]))
      .thenReturn(unitF)

    val mockCyaHtmlRepository: CyaHtmlRepository = mock[CyaHtmlRepository]
    when(mockCyaHtmlRepository.retrieve(any[SubmissionId])).thenReturn(
      Future.successful(
        Option(
          CyaHtmlData(
            submissionId = Fixtures.testSubmissionId,
            html = HtmlFormat.empty
          )
        )
      )
    )

    val mockUpscanJourneyRepository: UpscanJourneyRepository = mock[UpscanJourneyRepository]
    when(mockUpscanJourneyRepository.find(any[String]))
      .thenReturn(Future.successful(Some(readyFileUpload(Fixtures.testFileUploadReference))))

    val mockHeaderCarrierCreator: HeaderCarrierCreator = mock[HeaderCarrierCreator]
    when(mockHeaderCarrierCreator.create(any[RequestHeader])).thenReturn(hc)

    val mockUserAnswers: UserAnswers = mock[UserAnswers]
    val mockStcAuthorisedRequest: StcAuthorisedRequest[AnyContent] = mock[StcAuthorisedRequest[AnyContent]]
    val mockSession: Session = mock[Session]
    val stubBulkStatusService = new StubBulkStatusService
    val mockAuditService: AuditService = mock[AuditService]

    when(dataRequest.userAnswers).thenReturn(mockUserAnswers)
    when(dataRequest.request).thenReturn(mockStcAuthorisedRequest)
    when(dataRequest.request.affinityGroup).thenReturn(AffinityGroup.Individual)
    when(dataRequest.session).thenReturn(mockSession)
    when(mockUserAnswers.submissionId).thenReturn(submissionId)
    when(mockUserAnswers.fileUploadReference).thenReturn(Some(Fixtures.testFileUploadReference))
    when(mockStcAuthorisedRequest.subscriptionId).thenReturn(subscriptionId)


    val success: SubmissionCreateResponse = SubmissionCreateResponseSuccess(
      submissionId = submissionId,
      utrn = testUtrn,
      chargeReferences = List.empty[ChargeReference],
      taxDue = 123.45,
      paymentDueBy = LocalDate.now(),
      agentReference = None
    )

    val failure: SubmissionCreateResponse = SubmissionCreateResponseFailure

    val mockEtmpSubmissionService: EtmpSubmissionService = mock[EtmpSubmissionService]
    val mockSaveAndReturnClient: SaveAndReturnClient = mock[SaveAndReturnClient]
    val mockTransactionResponseRepository: TransactionResponseRepository = mock[TransactionResponseRepository]
    val mockSubscriptionService: SubscriptionService = mock[SubscriptionService]

    when(mockSaveAndReturnClient.deleteDraft(any[SubmissionId])(any[HeaderCarrier])).thenReturn(Future.successful(()))
    when(mockTransactionResponseRepository.store(any[SubmissionId], any[SubmissionCreateResponseSuccess])).thenReturn(Future.successful(()))
    when(mockSubscriptionService.getSubscription(any[SubscriptionId])(any[RequestHeader]))
      .thenReturn(Future.successful(Fixtures.testSubscription))
    
    when(mockEtmpSubmissionService.getSubmissionDataStf(any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
      .thenReturn(None)
    when(mockEtmpSubmissionService.getSubmissionDataSh03(any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
      .thenReturn(None)

    when(mockStcAuthorisedRequest.groupIdentifier).thenReturn(Fixtures.testGroupIdentifier.value)

    when(mockUpscanJourneyRepository.find(Fixtures.testFileUploadReference))
      .thenReturn(Future.successful(Some(readyFileUpload(Fixtures.testFileUploadReference))))

    val mockChecksumService: ChecksumService = mock[ChecksumService]
    when(mockChecksumService.storeHash(any(), any())).thenReturn(unitF)

    val mockParsedStcRowsRepository: ParsedStcRowsRepository = mock[ParsedStcRowsRepository]
    when(mockParsedStcRowsRepository.delete(any[String])).thenReturn(unitF)
    when(mockUserAnswers.clearFileUploadReference()).thenReturn(mockUserAnswers)

    when(mockSaveAndReturnClient.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(unitF)
  }

  "The service should" - {
    "Call NRS if ETMP succeeds" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleStf
      whenReady(outcome) { r =>
        verify(mockNrsService, org.mockito.Mockito.timeout(2000).times(1)).singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe SingleSubmissionOutcome.Submitted
      }
    }
    "Do not call NRS if ETMP fails" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleStf
      whenReady(outcome) { r =>
        verify(mockNrsService, never).singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe SingleSubmissionOutcome.SystemFailure
      }
    }
    "Return a validation failure outcome if ETMP rejects with a validation error" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(SubmissionCreateResponseValidationFailure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitSingleStf) { r =>
        verify(mockNrsService, never).singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe SingleSubmissionOutcome.ValidationFailure
      }
    }
    "Return a system failure outcome if the call to ETMP throws (e.g. a 5xx)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.failed(new RuntimeException("5xx")))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitSingleStf) { r =>
        verify(mockAuditService, times(1)).audit(any())(any())
        r mustBe SingleSubmissionOutcome.SystemFailure
      }
    }
    "Return a system failure outcome if the subscription cannot be retrieved" in new TestSetup {
      when(mockSubscriptionService.getSubscription(any[SubscriptionId])(any[RequestHeader])).thenReturn(Future.failed(new RuntimeException("no subscription")))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitSingleStf) { r =>
        verify(mockAuditService, times(1)).audit(any())(any())
        r mustBe SingleSubmissionOutcome.SystemFailure
      }
    }
    "Call NRS if ETMP succeeds (SH03)" in new TestSetup {
      when(dataRequest.request.affinityGroup).thenReturn(AffinityGroup.Organisation)
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(OrganisationUniqueIdentifier(Some(Fixtures.testUtr)))
      when(mockEtmpSubmissionService.submitSingleSh03(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleSh03
      whenReady(outcome) { r =>
        verify(mockNrsService, org.mockito.Mockito.timeout(2000).times(1)).singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe SingleSubmissionOutcome.Submitted
      }
    }
    "Do not call NRS if ETMP fails (SH03)" in new TestSetup {
      when(dataRequest.request.affinityGroup).thenReturn(AffinityGroup.Organisation)
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(OrganisationUniqueIdentifier(Some(Fixtures.testUtr)))
      when(mockEtmpSubmissionService.submitSingleSh03(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleSh03
      whenReady(outcome) { r =>
        verify(mockNrsService, never).singleSubmissionNotableEvent(any[CyaHtmlData], any[String])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe SingleSubmissionOutcome.SystemFailure
      }
    }
    "Call NRS if ETMP succeeds (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkStf(List(Fixtures.testValidatedStcRow))
      whenReady(outcome) { r =>
        verify(mockNrsService, org.mockito.Mockito.timeout(2000).times(1)).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Do not call NRS if ETMP fails (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkStf(List(Fixtures.testValidatedStcRow))
      whenReady(outcome) { r =>
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe false
      }
    }
    "Call NRS if ETMP succeeds (SH03 bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkSh03(List(Fixtures.testValidatedStcRow))
      whenReady(outcome) { r =>
        verify(mockNrsService, times(1)).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Do not call NRS if ETMP fails (SH03 bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkSh03(List(Fixtures.testValidatedStcRow))
      whenReady(outcome) { r =>
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe false
      }
    }
    "Send the CYA HTML and Upscan file upload to NRS (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockUpscanJourneyRepository, Mockito.timeout(1000).times(2)).find(Fixtures.testFileUploadReference)
        verify(mockNrsService, Mockito.timeout(1000)).bulkSubmissionNotableEvent(
          any[CyaHtmlData], org.mockito.ArgumentMatchers.eq(testUtrn), org.mockito.ArgumentMatchers.eq(submissionId), org.mockito.ArgumentMatchers.eq(readyFileUpload(Fixtures.testFileUploadReference))
        )(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Not call NRS when the file upload reference is missing (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      when(mockUserAnswers.fileUploadReference).thenReturn(None)
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockUpscanJourneyRepository, Mockito.after(500).never()).find(any[String])
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Not call NRS when the CYA HTML is missing (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      when(mockCyaHtmlRepository.retrieve(any[SubmissionId])).thenReturn(Future.successful(None))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockCyaHtmlRepository, Mockito.timeout(1000)).retrieve(submissionId)
        verify(mockUpscanJourneyRepository, Mockito.after(500).times(1)).find(any[String])
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Not call NRS when the Upscan file upload is missing (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      when(mockUpscanJourneyRepository.find(any[String])).thenReturn(Future.successful(None))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockUpscanJourneyRepository, Mockito.timeout(1000).times(2)).find(Fixtures.testFileUploadReference)
        verify(mockNrsService, Mockito.after(500).never()).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Call audit service if ETMP succeeds" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleStf
      whenReady(outcome) { r =>
        verify(mockAuditService, atLeastOnce).audit(any())(any())
        r mustBe SingleSubmissionOutcome.Submitted
      }
    }
    "Do not call audit service if ETMP fails" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitSingleStf
      whenReady(outcome) { r =>
        verify(mockAuditService, times(1)).audit(any())(any())
        r mustBe SingleSubmissionOutcome.SystemFailure
      }
    }
  }

  "The bulk submission should" - {

    trait BulkSetup extends TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)

      val partialFailure: SubmissionCreateResponse = SubmissionCreateResponsePartialFailure(
        submissionId = submissionId,
        successfulChargeReferences = List.empty[ChargeReference],
        failedRecords = Map(1 -> "001: invalid row"),
        taxDue = 123.45,
        paymentDueBy = LocalDate.now(),
        agentReference = None
      )

      def etmpRespondsWith(response: SubmissionCreateResponse): Unit = {
        when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
          .thenReturn(Future.successful(response))
        when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
          .thenReturn(Future.successful(response))
      }
    }

    "Store the hash of the uploaded file against the user group if ETMP succeeds" in new BulkSetup {
      etmpRespondsWith(success)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockChecksumService, times(1)).storeHash(eqTo(Fixtures.testGroupIdentifier), eqTo(uploadDetails.checksum))
        r mustBe true
      }
    }

    "Store the hash of the uploaded file against the user group if ETMP succeeds (SH03)" in new BulkSetup {
      etmpRespondsWith(success)
      whenReady(service.submitBulkSh03(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockChecksumService, times(1)).storeHash(eqTo(Fixtures.testGroupIdentifier), eqTo(uploadDetails.checksum))
        r mustBe true
      }
    }

    "Store the hash of the uploaded file if ETMP accepts only some of the rows" in new BulkSetup {
      etmpRespondsWith(partialFailure)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockChecksumService, times(1)).storeHash(eqTo(Fixtures.testGroupIdentifier), eqTo(uploadDetails.checksum))
        r mustBe false
      }
    }

    "Record the failed rows, file name, number of rows and journey type if ETMP accepts only some of the rows" in new BulkSetup {
      val mockBulkStatusService: BulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.markAsProcessing(any(), any())).thenReturn(Future.unit)
      when(mockBulkStatusService.markAsPartiallyFailed(any(), any(), any(), any(), any(), any())).thenReturn(Future.unit)
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.STF)
      val serviceWithMockStatus = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, mockBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      etmpRespondsWith(partialFailure)
      whenReady(serviceWithMockStatus.submitBulkStf(List(Fixtures.testValidatedStcRow, Fixtures.testValidatedStcRow))) { _ =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsPartiallyFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(Map(1 -> "001: invalid row")),
            eqTo(JourneyType.STF), eqTo(Some(uploadDetails.fileName)), eqTo(2))
      }
    }

    trait BulkPartialFailureSetup extends BulkSetup {
      val mockBulkStatusService: BulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.markAsProcessing(any(), any())).thenReturn(Future.unit)
      when(mockBulkStatusService.markAsPartiallyFailed(any(), any(), any(), any(), any(), any())).thenReturn(Future.unit)
      val serviceWithMockStatus = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, mockBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val rows = List(Fixtures.testValidatedStcRow, Fixtures.testValidatedStcRow)
      etmpRespondsWith(partialFailure)
    }

    // Some transfers were submitted, so the submission is no longer a draft. Only a total SH03 failure keeps its draft.
    "Delete the STF draft when ETMP accepts only some of the rows" in new BulkPartialFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.STF)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
      }
    }

    "Delete the SH03 draft when ETMP accepts only some of the rows" in new BulkPartialFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
      }
    }

    "Not save the draft without its file reference when ETMP accepts only some of the SH03 rows" in new BulkPartialFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
        verify(mockSaveAndReturnClient, never()).save(any[UserAnswers])(any[HeaderCarrier])
      }
    }

    "Not store the hash of the uploaded file if ETMP fails" in new BulkSetup {
      etmpRespondsWith(failure)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockChecksumService, never()).storeHash(any(), any())
        r mustBe false
      }
    }

    trait BulkFailureSetup extends BulkSetup {
      val mockBulkStatusService: BulkStatusService = mock[BulkStatusService]
      when(mockBulkStatusService.markAsProcessing(any[GroupIdentifier], any[SubmissionId])).thenReturn(Future.unit)
      when(mockBulkStatusService.markAsFailed(any[GroupIdentifier], any[SubmissionId], any[JourneyType], any[Option[String]], any[Int])).thenReturn(Future.unit)

      val serviceWithMockStatus = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, mockBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val rows = List(Fixtures.testValidatedStcRow, Fixtures.testValidatedStcRow)
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.STF)
    }

    "Mark the submission as failed with the uploaded file name and number of rows if ETMP fails" in new BulkFailureSetup {
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(Some(uploadDetails.fileName)), eqTo(2))
        r mustBe false
      }
    }

    "Mark the submission as failed with the uploaded file name and number of rows if ETMP fails (SH03)" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.SH03), eqTo(Some(uploadDetails.fileName)), eqTo(2))
        r mustBe false
      }
    }

    "Mark the submission as failed without a file name if the uploaded file cannot be found" in new BulkFailureSetup {
      when(mockUpscanJourneyRepository.find(any[String])).thenReturn(Future.failed(new RuntimeException("mongo down")))
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(None), eqTo(2))
        r mustBe false
      }
    }

    "Delete the draft after marking an STF submission as failed" in new BulkFailureSetup {
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        val inOrder = Mockito.inOrder(mockBulkStatusService, mockSaveAndReturnClient)
        inOrder.verify(mockBulkStatusService, Mockito.timeout(1000))
          .markAsFailed(any[GroupIdentifier], eqTo(submissionId), eqTo(JourneyType.STF), any[Option[String]], any[Int])
        inOrder.verify(mockSaveAndReturnClient, Mockito.timeout(1000)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
        r mustBe false
      }
    }

    "Not delete the draft when an SH03 submission fails" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(any[GroupIdentifier], eqTo(submissionId), eqTo(JourneyType.SH03), any[Option[String]], any[Int])
        verify(mockSaveAndReturnClient, Mockito.after(500).never()).deleteDraft(any[SubmissionId])(any[HeaderCarrier])
        r mustBe false
      }
    }

    "Save the SH03 draft without the file, then delete the parsed rows, when an SH03 submission fails" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { r =>
        val inOrder = Mockito.inOrder(mockBulkStatusService, mockUserAnswers, mockSaveAndReturnClient, mockParsedStcRowsRepository)
        inOrder.verify(mockBulkStatusService, Mockito.timeout(1000))
          .markAsFailed(any[GroupIdentifier], eqTo(submissionId), eqTo(JourneyType.SH03), any[Option[String]], any[Int])
        inOrder.verify(mockUserAnswers, Mockito.timeout(1000)).clearFileUploadReference()
        inOrder.verify(mockSaveAndReturnClient, Mockito.timeout(1000)).save(eqTo(mockUserAnswers))(any[HeaderCarrier])
        inOrder.verify(mockParsedStcRowsRepository, Mockito.timeout(1000)).delete(eqTo(Fixtures.testFileUploadReference))
        r mustBe false
      }
    }

    "Still delete the SH03 parsed rows if saving the draft fails" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      when(mockSaveAndReturnClient.save(any[UserAnswers])(any[HeaderCarrier])).thenReturn(Future.failed(new RuntimeException("save-and-return down")))
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows)) { r =>
        verify(mockParsedStcRowsRepository, Mockito.timeout(1000)).delete(eqTo(Fixtures.testFileUploadReference))
        r mustBe false
      }
    }

    "Not delete any parsed rows when an STF submission fails" in new BulkFailureSetup {
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
        verify(mockParsedStcRowsRepository, Mockito.after(500).never()).delete(any[String])
        r mustBe false
      }
    }

    "Not delete the STF draft if marking the submission as failed fails" in new BulkFailureSetup {
      when(mockBulkStatusService.markAsFailed(any[GroupIdentifier], any[SubmissionId], any[JourneyType], any[Option[String]], any[Int]))
        .thenReturn(Future.failed(new RuntimeException("mongo down")))
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        verify(mockSaveAndReturnClient, Mockito.after(500).never()).deleteDraft(any[SubmissionId])(any[HeaderCarrier])
        r mustBe false
      }
    }

    "Mark the submission as failed without a file name if there is no file upload reference in the user answers" in new BulkFailureSetup {
      when(mockUserAnswers.fileUploadReference).thenReturn(None)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(None), eqTo(2))
        r mustBe false
      }
    }

    "Not store a hash if there is no file upload reference in the user answers" in new BulkSetup {
      when(mockUserAnswers.fileUploadReference).thenReturn(None)
      etmpRespondsWith(success)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow))) { r =>
        verify(mockUpscanJourneyRepository, never()).find(any())
        verify(mockChecksumService, never()).storeHash(any(), any())
        r mustBe true
      }
    }

  }
