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

package services.fileupload

import base.SpecBase
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.STF
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.*
import uk.gov.hmrc.securitiestransferchargefrontend.services.fileupload.{StcFileValidationService, StcUploadParsingService, StcUploadProcessingService}

import java.io.ByteArrayInputStream
import base.stubs.StubReliefsService

class StcUploadProcessingServiceSpec extends SpecBase with MockitoSugar {

  private val stcUploadParsingService = mock[StcUploadParsingService]
  private val stcFileValidationService = mock[StcFileValidationService]

  private val service =
    new StcUploadProcessingService(
      stcUploadParsingService = stcUploadParsingService,
      stcFileValidationService = stcFileValidationService
    )

  private val uploadedFile = UploadedFile(
    fileName = "test.csv",
    mimeType = "text/csv",
    inputStream = new ByteArrayInputStream("data".getBytes)
  )

  private val headers = Seq("nameOfSeller")

  private val parsedRow = ParsedRow(
    rowNumber = 4,
    cells = Seq(
      ParsedCell(1, "Seller Ltd")
    )
  )

  private val validationResponse = StcFileValidationResponse(
    rows = Seq(
      ValidatedStcRow(
        parsedRow = ParsedStcRow(
          rowNumber = 4,
          buyerName = Some("Bob buyer"),
          buyerAddressInUK= Some(true),
          buyerAddressLine1= Some("1 Seller Street"),
          buyerAddressLine2= Some("Seller District"),
          buyerAddressLine3= Some("Seller City"),
          buyerAddressLine4= None,
          buyerPostcode= Some("AA1 1AA"),
          buyerCountry= Some("United Kingdom"),
          sellerName = Some("Seller 1"),
          sellerAddressInUK = None,
          sellerAddressLine1 = None,
          sellerAddressLine2 = None,
          sellerAddressLine3 = None,
          sellerAddressLine4 = None,
          sellerPostcode = None,
          sellerCountry = None,
          connectedPersons = None,
          applyingForRelief = None,
          whatReliefAreYouApplyingFor = None,
          securitiesTarget = None,
          companyRegistrationNumber = None,
          chargingPoint = ParsedValue.Missing,
          taxRate = None,
          whatTypeOfSecurities = None,
          typeOfShares = None,
          securitiesQuantity = None,
          amountPaidForSecurities = None,
          totalMarketValue = None,
          minSharePrice = None,
          maxSharePrice = None,
          sharePurchaseReason = None,
          purchaseForCancellation = None,
          purchasingShares = None,
          nominalValue = None
        ),
        validationErrors = Seq.empty
      )
    ),
    maxErrorsAllowed = 25
  )
  private val validationTime = 50L

  "StcUploadProcessingService.process" - {

    "parse then validate the uploaded file stream" in {
      val rowStream = Seq(parsedRow).iterator

      when(
        stcUploadParsingService.withVerifiedTemplateStream[StcFileValidationResponse](
          eqTo(uploadedFile),
          eqTo(affinityGroupKeyInd),
          eqTo(STF)
        )(any())
      ).thenAnswer { invocation =>
        val block = invocation.getArgument(3).asInstanceOf[(Seq[String], Iterator[ParsedRow]) => Either[(FileParseError, Long), StcFileValidationResponse]]
        block(headers, rowStream)
      }

      when(stcFileValidationService.validateStream(rowStream, headers, affinityGroupKeyInd, STF, StubReliefsService.names))
        .thenReturn(Right((validationResponse, validationTime)))

      service.process(uploadedFile, affinityGroupKeyInd, STF, StubReliefsService.names) mustBe Right((validationResponse, validationTime))
    }

    "return parse errors without validating" in {
      when(
        stcUploadParsingService.withVerifiedTemplateStream[StcFileValidationResponse](
          eqTo(uploadedFile),
          eqTo(affinityGroupKeyInd),
          eqTo(STF)
        )(any())
      ).thenReturn(Left((FileParseError.EmptyFile, 0L)))

      service.process(uploadedFile, affinityGroupKeyInd, STF, StubReliefsService.names) mustBe Left((FileParseError.EmptyFile, 0L))
    }
  }
}