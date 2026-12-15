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
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, isA, eq as eqTo}
import org.mockito.Mockito
import org.mockito.Mockito.*
import org.scalatest.{BeforeAndAfterEach, LoneElement}
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.{AnyContent, RequestHeader, Session}
import play.twirl.api.HtmlFormat
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.clients.{ReliefsUnavailableException, SaveAndReturnClient}
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.{AgentUniqueIdentifier, IndividualUniqueIdentifier, OrganisationUniqueIdentifier, StcAuthorisedRequest, StcDataRequest}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.{GroupIdentifier, SubmissionId, SubscriptionId, TransferType}
import uk.gov.hmrc.securitiestransferchargefrontend.domain.TransferType.{SH03, STF}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.{AuditModel, AuditType, JourneyStatus, JsonAuditModel, SH03PostSubmissionAuditModel, STFPostSubmissionAuditModel}
import uk.gov.hmrc.securitiestransferchargefrontend.models.audit.JourneyStatus.{SubmissionFailure, SubmissionSuccess}
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.bulk.CompanyDetails as BulkCompanyDetails
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.{AlfAddress, AlfConfirmedAddress, Country, SecuritiesTarget, TaxRate}
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.ValidatedStcRow
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.upscan.FileUpload
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.{AffinityData, RowTransforms, SingleTransferAgentDetails, SingleTransferDeclaration, SingleTransferRequest, StcChargeSuccess, StfTransaction}
import uk.gov.hmrc.securitiestransferchargefrontend.repositories.{CyaHtmlData, CyaHtmlRepository, ParsedStcRowsRepository, TransactionResponseRepository, UpscanJourneyRepository}
import uk.gov.hmrc.securitiestransferchargefrontend.services.*
import uk.gov.hmrc.securitiestransferchargefrontend.utils.HeaderCarrierCreator
import uk.gov.hmrc.securitiestransferchargefrontend.models.Relief

import java.time.LocalDate
import scala.concurrent.Future
import scala.jdk.CollectionConverters.*
import scala.util.Random

class TransactionSubmissionServiceSpec extends AnyFreeSpec with Matchers with SpecBase with ScalaFutures with MockitoSugar with BeforeAndAfterEach with AuditTestSupport with FileUploadFixtures with LoneElement:

  private val uploadedFileName = "transfers.xlsx"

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
    when(mockUserAnswers.journeyType).thenReturn(JourneyType.STF)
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
    when(mockEtmpSubmissionService.getBulkSubmissionDataStf(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
      .thenReturn(Seq.empty)
    when(mockEtmpSubmissionService.getBulkSubmissionDataSh03(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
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
      val outcome = service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)
      whenReady(outcome) { r =>
        verify(mockNrsService, org.mockito.Mockito.timeout(2000).times(1)).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Do not call NRS if ETMP fails (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)
      whenReady(outcome) { r =>
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe false
      }
    }
    "Call NRS if ETMP succeeds (SH03 bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkSh03(List(Fixtures.testValidatedStcRow), uploadedFileName)
      whenReady(outcome) { r =>
        verify(mockNrsService, times(1)).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe true
      }
    }
    "Do not call NRS if ETMP fails (SH03 bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(failure))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      val outcome = service.submitBulkSh03(List(Fixtures.testValidatedStcRow), uploadedFileName)
      whenReady(outcome) { r =>
        verify(mockNrsService, never).bulkSubmissionNotableEvent(any[CyaHtmlData], any[String], any[SubmissionId], any[FileUpload])(any[StcDataRequest[?]], any[HeaderCarrier])
        r mustBe false
      }
    }
    "Send the CYA HTML and Upscan file upload to NRS (bulk)" in new TestSetup {
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(IndividualUniqueIdentifier(Fixtures.testNino))
      when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier])).thenReturn(Future.successful(success))
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
        verify(mockChecksumService, times(1)).storeHash(eqTo(Fixtures.testGroupIdentifier), eqTo(uploadDetails.checksum))
        r mustBe true
      }
    }

    "Store the hash of the uploaded file against the user group if ETMP succeeds (SH03)" in new BulkSetup {
      etmpRespondsWith(success)
      whenReady(service.submitBulkSh03(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
        verify(mockChecksumService, times(1)).storeHash(eqTo(Fixtures.testGroupIdentifier), eqTo(uploadDetails.checksum))
        r mustBe true
      }
    }

    "Store the hash of the uploaded file if ETMP accepts only some of the rows" in new BulkSetup {
      etmpRespondsWith(partialFailure)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(serviceWithMockStatus.submitBulkStf(List(Fixtures.testValidatedStcRow, Fixtures.testValidatedStcRow), uploadedFileName)) { _ =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsPartiallyFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(Map(1 -> "001: invalid row")),
            eqTo(JourneyType.STF), eqTo(Some(uploadedFileName)), eqTo(2))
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
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
      }
    }

    "Delete the SH03 draft when ETMP accepts only some of the rows" in new BulkPartialFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
      }
    }

    "Not save the draft without its file reference when ETMP accepts only some of the SH03 rows" in new BulkPartialFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { _ =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000).times(1)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
        verify(mockSaveAndReturnClient, never()).save(any[UserAnswers])(any[HeaderCarrier])
      }
    }

    "Not store the hash of the uploaded file if ETMP fails" in new BulkSetup {
      etmpRespondsWith(failure)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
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
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(Some(uploadedFileName)), eqTo(2))
        r mustBe false
      }
    }

    "Mark the submission as failed with the uploaded file name and number of rows if ETMP fails (SH03)" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.SH03), eqTo(Some(uploadedFileName)), eqTo(2))
        r mustBe false
      }
    }

    "Store the file name from the parsed rows, not the upload record, which may have expired" in new BulkFailureSetup {
      when(mockUpscanJourneyRepository.find(any[String])).thenReturn(Future.successful(None))
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(Some(uploadedFileName)), eqTo(2))
        r mustBe false
      }
    }

    "Delete the draft after marking an STF submission as failed" in new BulkFailureSetup {
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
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
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(any[GroupIdentifier], eqTo(submissionId), eqTo(JourneyType.SH03), any[Option[String]], any[Int])
        verify(mockSaveAndReturnClient, Mockito.after(500).never()).deleteDraft(any[SubmissionId])(any[HeaderCarrier])
        r mustBe false
      }
    }

    "Save the SH03 draft without the file, then delete the parsed rows, when an SH03 submission fails" in new BulkFailureSetup {
      when(mockUserAnswers.journeyType).thenReturn(JourneyType.SH03)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { r =>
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
      whenReady(serviceWithMockStatus.submitBulkSh03(rows, uploadedFileName)) { r =>
        verify(mockParsedStcRowsRepository, Mockito.timeout(1000)).delete(eqTo(Fixtures.testFileUploadReference))
        r mustBe false
      }
    }

    "Not delete any parsed rows when an STF submission fails" in new BulkFailureSetup {
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
        verify(mockSaveAndReturnClient, Mockito.timeout(1000)).deleteDraft(eqTo(submissionId))(any[HeaderCarrier])
        verify(mockParsedStcRowsRepository, Mockito.after(500).never()).delete(any[String])
        r mustBe false
      }
    }

    "Not delete the STF draft if marking the submission as failed fails" in new BulkFailureSetup {
      when(mockBulkStatusService.markAsFailed(any[GroupIdentifier], any[SubmissionId], any[JourneyType], any[Option[String]], any[Int]))
        .thenReturn(Future.failed(new RuntimeException("mongo down")))
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
        verify(mockSaveAndReturnClient, Mockito.after(500).never()).deleteDraft(any[SubmissionId])(any[HeaderCarrier])
        r mustBe false
      }
    }

    "Mark the submission as failed with the file name even if there is no file upload reference in the user answers" in new BulkFailureSetup {
      when(mockUserAnswers.fileUploadReference).thenReturn(None)
      etmpRespondsWith(failure)
      whenReady(serviceWithMockStatus.submitBulkStf(rows, uploadedFileName)) { r =>
        verify(mockBulkStatusService, Mockito.timeout(1000).times(1))
          .markAsFailed(eqTo(Fixtures.testGroupIdentifier), eqTo(submissionId), eqTo(JourneyType.STF), eqTo(Some(uploadedFileName)), eqTo(2))
        r mustBe false
      }
    }

    "Not store a hash if there is no file upload reference in the user answers" in new BulkSetup {
      when(mockUserAnswers.fileUploadReference).thenReturn(None)
      etmpRespondsWith(success)
      whenReady(service.submitBulkStf(List(Fixtures.testValidatedStcRow), uploadedFileName)) { r =>
        verify(mockUpscanJourneyRepository, never()).find(any())
        verify(mockChecksumService, never()).storeHash(any(), any())
        r mustBe true
      }
    }

  }

  "The post-submission audit, for every journey and affinity group, should" - {

    val journeysAndAffinities = Seq(
      (STF, AffinityGroup.Individual),
      (STF, AffinityGroup.Organisation),
      (STF, AffinityGroup.Agent),
      (SH03, AffinityGroup.Organisation),
      (SH03, AffinityGroup.Agent)
    )

    case class AuditedCharge(transferNumber: Int, utrn: String, chargeReference: String, chargeType: Option[String], description: String, amount: BigDecimal, dueDate: String)
    case class AuditedBatch(currentBatch: Int, totalBatches: Int, totalTransfers: Int, transferMethod: String, affinityGroup: String, reference: String, versionNumber: Int,
                            transfers: Seq[(Int, Seq[AuditedCharge])], purchasingShares: Seq[Boolean])

    def agentDetailsFor(affinityGroup: AffinityGroup): Option[SingleTransferAgentDetails] =
      Option.when(affinityGroup == AffinityGroup.Agent)(
        SingleTransferAgentDetails("Good Agent", Some("1 Agent Street"), None, None, None, "ZZ1 1ZZ", "GB", "07777777777", "agent@example.com", Some("AGENT-REF"))
      )

    def expectedReference(affinityGroup: AffinityGroup): String = agentDetailsFor(affinityGroup).flatMap(_.clientReference).getOrElse("")

    class AuditSetup(affinityGroup: AffinityGroup) extends TestSetup {
      private val agentDetails = agentDetailsFor(affinityGroup)
      when(mockStcAuthorisedRequest.affinityGroup).thenReturn(affinityGroup)
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(affinityGroup match {
        case AffinityGroup.Individual   => IndividualUniqueIdentifier(Fixtures.testNino)
        case AffinityGroup.Organisation => OrganisationUniqueIdentifier(Some(Fixtures.testUtr))
        case _                          => AgentUniqueIdentifier(Some(Fixtures.testArn))
      })
      when(mockStcAuthorisedRequest.credentialId).thenReturn(Fixtures.testCredentialId)
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, new StubReliefsService(), mockParsedStcRowsRepository)

      private val reliefs = Seq(Relief("Group relief", 100))
      private val address = AlfConfirmedAddress("audit-ref", Some("id"), AlfAddress(List("5 High Street", "Leeds"), "LS1 1AA", Country("United Kingdom", "GB")))
      private val stfTransaction = StfTransaction(
        agentReference = None, confirmedAddress = None, nameOfBuyer = Some("John Smith"), buyerAddress = Some(address),
        nameOfSeller = "Helen Jones", sellerAddress = address, connectedPersons = false, applyingForRelief = false,
        whatReliefAreYouApplyingFor = None, securitiesTarget = SecuritiesTarget("Business 1", Some("12345678")), chargingPoint = LocalDate.of(2026, 6, 15),
        taxRate = TaxRate.HalfPercent, purchasingShares = true, detailsOfThisTransfer = None, otherSecuritiesType = None,
        amountPaidForSecurities = Some(BigDecimal(8000)), totalMarketValue = None
      )
      private val declaration = SingleTransferDeclaration(None, None, "John Bull", "10 High Street", None, None, None, "BL2 5TT", "UK", None, true)

      private def stfRequest(row: ValidatedStcRow): SingleTransferRequest =
        RowTransforms.fromValidatedStcRowToStfRequest(row.parsedRow, Fixtures.individualAffinityData, reliefs, None).copy(agentDetails = agentDetails)

      private def sh03Request(row: ValidatedStcRow): SingleTransferRequest =
        RowTransforms.fromValidatedStcRowToSh03Request(BulkCompanyDetails("Bulk Co Ltd", "87654321"))(row.parsedRow, Fixtures.individualAffinityData, reliefs).copy(agentDetails = agentDetails)

      def etmpReturns(charges: Seq[StcChargeSuccess]): Future[SubmissionCreateResponse] =
        Future.successful(SubmissionCreateResponseSuccess(submissionId, testUtrn, charges.map(_.chargeReference), charges.map(_.chargeAmount).sum, LocalDate.now(), None, charges))

      def submitBulk(journey: TransferType, rows: Seq[ValidatedStcRow], etmpResponse: Future[SubmissionCreateResponse]): Boolean = journey match {
        case STF =>
          when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
            .thenReturn(etmpResponse)
          when(mockEtmpSubmissionService.getBulkSubmissionDataStf(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
            .thenReturn(rows.map(stfRequest))
          service.submitBulkStf(rows, uploadedFileName).futureValue
        case _ =>
          when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
            .thenReturn(etmpResponse)
          when(mockEtmpSubmissionService.getBulkSubmissionDataSh03(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
            .thenReturn(Some(declaration -> rows.map(sh03Request)))
          service.submitBulkSh03(rows, uploadedFileName).futureValue
      }

      def submitSingle(journey: TransferType, charges: Seq[StcChargeSuccess]): SingleSubmissionOutcome = {
        val row = ValidatedStcRow.withNoErrors(Fixtures.testValidatedStcRow.parsedRow.copy(rowNumber = 1))
        journey match {
          case STF =>
            when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpReturns(charges))
            when(mockEtmpSubmissionService.getSubmissionDataStf(any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
              .thenReturn(Some(stfRequest(row) -> stfTransaction))
            service.submitSingleStf.futureValue
          case _ =>
            when(mockEtmpSubmissionService.submitSingleSh03(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpReturns(charges))
            when(mockEtmpSubmissionService.getSubmissionDataSh03(any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
              .thenReturn(Some(declaration -> sh03Request(row)))
            service.submitSingleSh03.futureValue
        }
      }

      def sentSubmissionAudits(): Seq[AuditedBatch] = {
        val captor = ArgumentCaptor.forClass(classOf[JsonAuditModel])
        verify(mockAuditService, atLeastOnce()).audit(captor.capture())(any())
        captor.getAllValues.asScala.toSeq.collect {
          case STFPostSubmissionAuditModel(d) =>
            AuditedBatch(d.currentBatch, d.totalBatches, d.totalTransfers, d.transferMethod, d.affinityGroup, d.reference, d.versionNumber, d.transfers.map { t =>
              t.transferNumber -> t.transferCharges.map(c => AuditedCharge(c.transferNumber, c.uniqueTransferReferenceNumber, c.chargeReference, Some(c.chargeType), c.chargeTypeDescription, c.chargeAmount, c.chargeDueDate))
            }, d.transfers.map(_.transferDetails.buyerPurchasingShares))
          case SH03PostSubmissionAuditModel(d) =>
            AuditedBatch(d.currentBatch, d.totalBatches, d.totalTransfers, d.transferMethod, d.affinityGroup, d.reference, d.versionNumber, d.transfers.map { t =>
              t.transferNumber -> t.transferCharges.map(c => AuditedCharge(c.transferNumber, c.uniqueTransferReferenceNumber, c.chargeReference, None, c.chargeTypeDescription, c.chargeAmount, c.chargeDueDate))
            }, Seq.empty)
        }
      }

      def audited(journey: TransferType, transferNumber: Int)(charge: StcChargeSuccess): AuditedCharge =
        AuditedCharge(transferNumber, charge.utrn, charge.chargeReference, Option.when(journey == STF)(charge.chargeType),
          charge.chargeTypeDescription, charge.chargeAmount, charge.chargeDueDate)
    }

    val chargeKinds = Seq("STT" -> "Stamp Taxes on Transfers", "LFP" -> "Late filing penalty", "LPP" -> "Late payment penalty", "LPI" -> "Late payment interest")

    def randomCharges(random: Random, rows: Seq[ValidatedStcRow]): Seq[StcChargeSuccess] =
      random.shuffle(rows.flatMap { row =>
        val recordId = row.parsedRow.rowNumber
        random.shuffle(chargeKinds).take(1 + random.nextInt(3)).map { case (chargeType, description) =>
          StcChargeSuccess(recordId, s"UTRN$recordId", description, s"XREF$recordId-$chargeType", chargeType,
            BigDecimal(random.nextInt(100000)) / 100, s"2026-06-${10 + random.nextInt(18)}")
        }
      })

    journeysAndAffinities.foreach { case (journey, affinityGroup) =>

      s"send 699 random $journey transfers for $affinityGroup in batches of 100, each with all its charges and the right numbers" in new AuditSetup(affinityGroup) {
        val uploaded = (4 to 702).map(n => ValidatedStcRow.withNoErrors(Fixtures.testValidatedStcRow.parsedRow.copy(rowNumber = n, purchasingShares = Some(n % 2 == 0))))
        val charges = randomCharges(new Random(699), uploaded)

        submitBulk(journey, uploaded, etmpReturns(charges)) mustBe true

        val batches = sentSubmissionAudits()
        batches.map(b => (b.currentBatch, b.totalBatches, b.totalTransfers, b.transfers.size)) mustBe
          (1 to 7).map(batch => (batch, 7, 699, if batch == 7 then 99 else 100))
        batches.map(b => (b.transferMethod, b.affinityGroup, b.reference, b.versionNumber)).distinct mustBe
          Seq(("moreThanOneAtATime", affinityGroup.toString, expectedReference(affinityGroup), 0))
        if journey == STF then batches.flatMap(_.purchasingShares) mustBe uploaded.map(_.parsedRow.rowNumber % 2 == 0)

        val transfers = batches.flatMap(_.transfers)
        transfers.map(_._1) mustBe (1 to 699)
        transfers.foreach { case (transferNumber, auditedCharges) =>
          val recordId = transferNumber + 3
          auditedCharges mustBe charges.filter(_.recordId == recordId).map(audited(journey, transferNumber))
        }
        transfers.map(_._2.size).sum mustBe charges.size
      }

      s"send no $journey transfer audit for $affinityGroup when ETMP accepts only some of the rows" in new AuditSetup(affinityGroup) {
        val partialFailure = SubmissionCreateResponsePartialFailure(submissionId, Seq("XREF4-STT"), Map(5 -> "001: invalid row"), 123.45, LocalDate.now(), None)
        val uploaded = Seq(4, 5).map(n => ValidatedStcRow.withNoErrors(Fixtures.testValidatedStcRow.parsedRow.copy(rowNumber = n)))

        submitBulk(journey, uploaded, Future.successful(partialFailure)) mustBe false

        verify(mockAuditService, never()).audit(isA(classOf[STFPostSubmissionAuditModel]))(any())
        verify(mockAuditService, never()).audit(isA(classOf[SH03PostSubmissionAuditModel]))(any())
      }

      s"send a single $journey transfer for $affinityGroup with every charge ETMP returned" in new AuditSetup(affinityGroup) {
        val charges = Seq(
          StcChargeSuccess(1, "UTRN1", "Stamp Taxes on Transfers", "XREF1-STT", "STT", BigDecimal("177.00"), "2026-06-09"),
          StcChargeSuccess(1, "UTRN1", "Late filing penalty", "XREF1-LFP", "LFP", BigDecimal("100.00"), "2026-06-15"),
          StcChargeSuccess(1, "UTRN1", "Late payment interest", "XREF1-LPI", "LPI", BigDecimal("5.00"), "2026-06-20")
        )

        submitSingle(journey, charges) mustBe SingleSubmissionOutcome.Submitted

        val audit = sentSubmissionAudits().loneElement
        (audit.currentBatch, audit.totalBatches, audit.totalTransfers, audit.transferMethod, audit.affinityGroup, audit.reference, audit.versionNumber) mustBe
          (1, 1, 1, "oneAtATime", affinityGroup.toString, expectedReference(affinityGroup), 0)
        audit.transfers mustBe Seq(1 -> charges.map(audited(journey, 1)))
      }
    }
  }

  "The single and bulk submission journey status audit, for every journey and affinity group, should" - {

    val journeysAndAffinities = Seq(
      (STF, AffinityGroup.Individual),
      (STF, AffinityGroup.Organisation),
      (STF, AffinityGroup.Agent),
      (SH03, AffinityGroup.Organisation),
      (SH03, AffinityGroup.Agent)
    )

    class StatusSetup(journey: TransferType, affinityGroup: AffinityGroup,
                      reliefsService: ReliefsService = new StubReliefsService()) extends TestSetup {
      when(mockStcAuthorisedRequest.affinityGroup).thenReturn(affinityGroup)
      when(mockStcAuthorisedRequest.uniqueIdentifier).thenReturn(affinityGroup match {
        case AffinityGroup.Individual   => IndividualUniqueIdentifier(Fixtures.testNino)
        case AffinityGroup.Organisation => OrganisationUniqueIdentifier(Some(Fixtures.testUtr))
        case _                          => AgentUniqueIdentifier(Some(Fixtures.testArn))
      })
      when(mockStcAuthorisedRequest.credentialId).thenReturn(Fixtures.testCredentialId)
      when(mockUserAnswers.journeyType).thenReturn(if journey == STF then JourneyType.STF else JourneyType.SH03)
      val service = new TransactionSubmissionServiceImpl(mockHeaderCarrierCreator, mockEtmpSubmissionService, mockSaveAndReturnClient, mockNrsService, mockCyaHtmlRepository, mockTransactionResponseRepository, stubBulkStatusService, mockSubscriptionService, mockAuditService, mockUpscanJourneyRepository, mockChecksumService, reliefsService, mockParsedStcRowsRepository)

      def submitBulk(etmpResponse: Future[SubmissionCreateResponse]): Future[Boolean] = {
        val rows = List(Fixtures.testValidatedStcRow, Fixtures.testValidatedStcRow)
        journey match {
          case STF =>
            when(mockEtmpSubmissionService.submitBulkStf(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpResponse)
            service.submitBulkStf(rows, uploadedFileName)
          case _ =>
            when(mockEtmpSubmissionService.submitBulkSH03(any[SubscriptionId], any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpResponse)
            service.submitBulkSh03(rows, uploadedFileName)
        }
      }

      def submitSingle(etmpResponse: Future[SubmissionCreateResponse]): SingleSubmissionOutcome =
        journey match {
          case STF =>
            when(mockEtmpSubmissionService.submitSingleStf(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpResponse)
            service.submitSingleStf.futureValue
          case _ =>
            when(mockEtmpSubmissionService.submitSingleSh03(any[SubscriptionId], any[UserAnswers], any[AffinityData], any[Seq[Relief]])(any[HeaderCarrier]))
              .thenReturn(etmpResponse)
            service.submitSingleSh03.futureValue
        }

      def expectedEvent(journeyStatus: JourneyStatus): AuditModel =
        AuditModel(journeyStatus, subscriptionId, affinityGroup, Fixtures.testCredentialId, Some(submissionId), AuditType.fromTransferType(journey))

      def sentJourneyStatusEvents(): Seq[AuditModel] = {
        val captor = ArgumentCaptor.forClass(classOf[JsonAuditModel])
        verify(mockAuditService, atLeastOnce()).audit(captor.capture())(any())
        captor.getAllValues.asScala.toSeq.collect { case event: AuditModel => event }
      }

      def sentJourneyStatusEventsOnceFailureIsHandled(): Seq[AuditModel] = {
        verify(mockAuditService, Mockito.after(500).atLeastOnce()).audit(isA(classOf[AuditModel]))(any())
        sentJourneyStatusEvents()
      }
    }

    journeysAndAffinities.foreach { case (journey, affinityGroup) =>

      s"send exactly one SubmitSuccess for $journey $affinityGroup when ETMP accepts every row" in new StatusSetup(journey, affinityGroup) {
        submitBulk(Future.successful(success)).futureValue mustBe true
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionSuccess)
      }

      s"send exactly one SubmitFailure for $journey $affinityGroup when ETMP rejects the submission" in new StatusSetup(journey, affinityGroup) {
        submitBulk(Future.successful(failure)).futureValue mustBe false
        sentJourneyStatusEventsOnceFailureIsHandled().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send exactly one SubmitFailure for $journey $affinityGroup when ETMP rejects the submission with a validation error" in new StatusSetup(journey, affinityGroup) {
        submitBulk(Future.successful(SubmissionCreateResponseValidationFailure)).futureValue mustBe false
        sentJourneyStatusEventsOnceFailureIsHandled().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send exactly one SubmitFailure for $journey $affinityGroup when the reliefs are unavailable" in new StatusSetup(journey, affinityGroup,
        reliefsService = new ReliefsService {
          override def getReliefs()(implicit hc: HeaderCarrier): Future[Seq[Relief]] = Future.failed(new ReliefsUnavailableException("down"))
        }) {
        submitBulk(Future.successful(success)).futureValue mustBe false
        sentJourneyStatusEventsOnceFailureIsHandled().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send only the SubmitSuccess for $journey $affinityGroup when handling ETMP's success response fails" in new StatusSetup(journey, affinityGroup) {
        when(mockEtmpSubmissionService.getBulkSubmissionDataStf(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
          .thenThrow(new RuntimeException("cannot build the audit data"))
        when(mockEtmpSubmissionService.getBulkSubmissionDataSh03(any[Seq[ValidatedStcRow]], any[UserAnswers], any[AffinityData], any[Seq[Relief]]))
          .thenThrow(new RuntimeException("cannot build the audit data"))
        submitBulk(Future.successful(success)).failed.futureValue.getMessage mustBe "cannot build the audit data"
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionSuccess)
      }

      s"send exactly one SubmitSuccess for a single $journey $affinityGroup submission ETMP accepts" in new StatusSetup(journey, affinityGroup) {
        submitSingle(Future.successful(success)) mustBe SingleSubmissionOutcome.Submitted
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionSuccess)
      }

      s"send exactly one SubmitFailure for a single $journey $affinityGroup submission ETMP rejects" in new StatusSetup(journey, affinityGroup) {
        submitSingle(Future.successful(failure)) mustBe SingleSubmissionOutcome.SystemFailure
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send exactly one SubmitFailure for a single $journey $affinityGroup submission ETMP rejects with a validation error" in new StatusSetup(journey, affinityGroup) {
        submitSingle(Future.successful(SubmissionCreateResponseValidationFailure)) mustBe SingleSubmissionOutcome.ValidationFailure
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send exactly one SubmitFailure for a single $journey $affinityGroup submission when the call to ETMP throws (e.g. a 5xx)" in new StatusSetup(journey, affinityGroup) {
        submitSingle(Future.failed(new RuntimeException("5xx"))) mustBe SingleSubmissionOutcome.SystemFailure
        sentJourneyStatusEvents().loneElement mustBe expectedEvent(SubmissionFailure)
      }

      s"send no journey status event for $journey $affinityGroup when ETMP accepts only some of the rows" in new StatusSetup(journey, affinityGroup) {
        val partialFailure = SubmissionCreateResponsePartialFailure(submissionId, Seq("XREF4-STT"), Map(5 -> "001: invalid row"), 123.45, LocalDate.now(), None)
        submitBulk(Future.successful(partialFailure)).futureValue mustBe false
        verify(mockAuditService, Mockito.after(500).never()).audit(isA(classOf[AuditModel]))(any())
      }
    }
  }
