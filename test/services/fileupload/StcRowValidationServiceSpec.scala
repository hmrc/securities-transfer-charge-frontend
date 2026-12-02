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
import play.api.i18n.MessagesApi
import uk.gov.hmrc.securitiestransferchargefrontend.config.FrontendAppConfig
import uk.gov.hmrc.securitiestransferchargefrontend.forms.shared.BulkTotalMarketValueFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.forms.stf.shared.*
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.fileupload.{FileParseError, ParsedCell, ParsedRow}
import uk.gov.hmrc.securitiestransferchargefrontend.services.fileupload.*
import uk.gov.hmrc.securitiestransferchargefrontend.forms.stf.fileUpload.{AmountPaidForSecuritiesFormProvider, SecuritiesTargetFormProvider}
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.{SH03, STF}
import base.stubs.StubReliefsService

class StcRowValidationServiceSpec extends SpecBase {

  private val app = applicationBuilder().build()
  private val messagesApi: MessagesApi = app.injector.instanceOf[MessagesApi]
  private val support = new StcValidationSupport

  private val appConfig: FrontendAppConfig = app.injector.instanceOf[FrontendAppConfig]

  private val service =
    new StcRowValidationService(
      stcBasicRowValidator = new StcBasicRowValidator(
        support = support,
        messagesApi = messagesApi,
        appConfig = appConfig,
        nameOfSellerFormProvider = new NameOfSellerFormProvider,
        securitiesTargetFormProvider = new SecuritiesTargetFormProvider,
        nameOfBuyerFormProvider = new NameOfBuyerFormProvider,
        amountPaidForSecuritiesFormProvider = new AmountPaidForSecuritiesFormProvider
      ),
      stcConditionalRowValidator = new StcConditionalRowValidator(
        support = support,
        messagesApi = messagesApi,
        totalMarketValueFormProvider = new BulkTotalMarketValueFormProvider
      )
    )

  private val headers: Seq[String] =
    Seq(
      "STF",
      StcColumns.sellerName,
      StcColumns.sellerAddressInUK,
      StcColumns.sellerAddressLine1,
      StcColumns.sellerPostcode,
      StcColumns.connectedPersons,
      StcColumns.applyingForRelief,
      StcColumns.whatRelief,
      StcColumns.securitiesTarget,
      StcColumns.companyRegistrationNumber,
      StcColumns.chargingPoint,
      StcColumns.taxRate,
      StcColumns.whatTypeOfSecurities,
      StcColumns.securitiesQuantity,
      StcColumns.amountPaidForSecurities,
      StcColumns.totalMarketValue,
      StcColumns.typeOfShares,
      StcColumns.purchasingShares
    )

  implicit val columnIndex: ColumnIndexBuilder = new ColumnIndexBuilder(headers)

  "StcRowValidationService.validateStream" - {

    "return no errors for a valid row" in {
      val row = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.sellerName).getOrElse(-1), "Seller Ltd"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressInUK).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressLine1).getOrElse(-1), "1 Seller Street"),
          ParsedCell(columnIndex.find(StcColumns.sellerPostcode).getOrElse(-1), "AA1 1AA"),
          ParsedCell(columnIndex.find(StcColumns.connectedPersons).getOrElse(-1), "no"),
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "no"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.securitiesTarget).getOrElse(-1), "Target Ltd"),
          ParsedCell(columnIndex.find(StcColumns.companyRegistrationNumber).getOrElse(-1), "12345678"),
          ParsedCell(columnIndex.find(StcColumns.chargingPoint).getOrElse(-1), "20/02/2026"),
          ParsedCell(columnIndex.find(StcColumns.taxRate).getOrElse(-1), "0.5%"),
          ParsedCell(columnIndex.find(StcColumns.whatTypeOfSecurities).getOrElse(-1), "shares"),
          ParsedCell(columnIndex.find(StcColumns.typeOfShares).getOrElse(-1), "ordinary"),
          ParsedCell(columnIndex.find(StcColumns.securitiesQuantity).getOrElse(-1), "100"),
          ParsedCell(columnIndex.find(StcColumns.amountPaidForSecurities).getOrElse(-1), "1000"),
          ParsedCell(columnIndex.find(StcColumns.totalMarketValue).getOrElse(-1), "1500"),
          ParsedCell(columnIndex.find(StcColumns.purchasingShares).getOrElse(-1), "yes")
        )
      )

      val result = service.validateStream(Seq(row).iterator, headers, affinityGroupKeyInd, STF, 25, 10000, reliefNames = StubReliefsService.names)

      result.isRight mustBe true
      result.toOption.get._1.head.validationErrors mustBe Seq.empty
    }

    "store a relief name that differs only by case or spaces with its official name, so later exact matches find it" in {
      val row = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.sellerName).getOrElse(-1), "Seller Ltd"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressInUK).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressLine1).getOrElse(-1), "1 Seller Street"),
          ParsedCell(columnIndex.find(StcColumns.sellerPostcode).getOrElse(-1), "AA1 1AA"),
          ParsedCell(columnIndex.find(StcColumns.connectedPersons).getOrElse(-1), "no"),
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), "  group RELIEF "),
          ParsedCell(columnIndex.find(StcColumns.securitiesTarget).getOrElse(-1), "Target Ltd"),
          ParsedCell(columnIndex.find(StcColumns.companyRegistrationNumber).getOrElse(-1), "12345678"),
          ParsedCell(columnIndex.find(StcColumns.chargingPoint).getOrElse(-1), "20/02/2026"),
          ParsedCell(columnIndex.find(StcColumns.taxRate).getOrElse(-1), "0.5%"),
          ParsedCell(columnIndex.find(StcColumns.whatTypeOfSecurities).getOrElse(-1), "shares"),
          ParsedCell(columnIndex.find(StcColumns.typeOfShares).getOrElse(-1), "ordinary"),
          ParsedCell(columnIndex.find(StcColumns.securitiesQuantity).getOrElse(-1), "100"),
          ParsedCell(columnIndex.find(StcColumns.amountPaidForSecurities).getOrElse(-1), "1000"),
          ParsedCell(columnIndex.find(StcColumns.totalMarketValue).getOrElse(-1), "1500"),
          ParsedCell(columnIndex.find(StcColumns.purchasingShares).getOrElse(-1), "yes")
        )
      )

      val result = service.validateStream(Seq(row).iterator, headers, affinityGroupKeyInd, STF, 25, 10000, reliefNames = StubReliefsService.names)

      val rows = result.toOption.get._1
      rows.head.parsedRow.whatReliefAreYouApplyingFor mustBe Some("Group Relief")
      rows.head.validationErrors.exists(_.fieldName == "whatReliefAreYouApplyingFor") mustBe false
    }

    "leave a relief name that already matches exactly, and an unknown one, unchanged" in {
      def relief(value: String) = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), value)
        )
      )

      def nameAfter(value: String) =
        service.validateStream(Seq(relief(value)).iterator, headers, affinityGroupKeyInd, STF, 25, 10000, reliefNames = StubReliefsService.names)
          .toOption.get._1.head.parsedRow.whatReliefAreYouApplyingFor

      nameAfter("Group Relief") mustBe Some("Group Relief")
      nameAfter("Made Up Relief") mustBe Some("Made Up Relief")
    }

    "combine basic and conditional validation errors" in {
      val row = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.sellerName).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressInUK).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressLine1).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.sellerPostcode).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.connectedPersons).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.securitiesTarget).getOrElse(-1), "Target Ltd"),
          ParsedCell(columnIndex.find(StcColumns.companyRegistrationNumber).getOrElse(-1), "12345678"),
          ParsedCell(columnIndex.find(StcColumns.chargingPoint).getOrElse(-1), "20/02/2026"),
          ParsedCell(columnIndex.find(StcColumns.taxRate).getOrElse(-1), "0.5%"),
          ParsedCell(columnIndex.find(StcColumns.whatTypeOfSecurities).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.typeOfShares).getOrElse(-1), "shares"),
          ParsedCell(columnIndex.find(StcColumns.securitiesQuantity).getOrElse(-1), "100"),
          ParsedCell(columnIndex.find(StcColumns.amountPaidForSecurities).getOrElse(-1), "1000"),
          ParsedCell(columnIndex.find(StcColumns.totalMarketValue).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.purchasingShares).getOrElse(-1), "maybe")
        )
      )

      val result = service.validateStream(Seq(row).iterator, headers, affinityGroupKeyInd, STF, 25, 10000, reliefNames = StubReliefsService.names)

      result.isRight mustBe true
      val errors = result.toOption.get._1.head.validationErrors.map(_.fieldName)

      errors must contain allOf(
        "sellerName",
        "sellerAddressLine1",
        "sellerPostcode",
        "whatReliefAreYouApplyingFor",
        "totalMarketValue",
        "purchasingShares"
      )
    }

    "stop processing rows once maxErrorsAllowed is exceeded" in {
      val badRowTemplate = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.sellerName).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressInUK).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressLine1).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.sellerPostcode).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.connectedPersons).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.securitiesTarget).getOrElse(-1), "Target Ltd"),
          ParsedCell(columnIndex.find(StcColumns.companyRegistrationNumber).getOrElse(-1), "12345678"),
          ParsedCell(columnIndex.find(StcColumns.chargingPoint).getOrElse(-1), "20/02/2026"),
          ParsedCell(columnIndex.find(StcColumns.taxRate).getOrElse(-1), "0.5%"),
          ParsedCell(columnIndex.find(StcColumns.whatTypeOfSecurities).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.typeOfShares).getOrElse(-1), "shares"),
          ParsedCell(columnIndex.find(StcColumns.securitiesQuantity).getOrElse(-1), "100"),
          ParsedCell(columnIndex.find(StcColumns.amountPaidForSecurities).getOrElse(-1), "1000"),
          ParsedCell(columnIndex.find(StcColumns.totalMarketValue).getOrElse(-1), "")
        )
      )

      val badRow1 = badRowTemplate.copy(rowNumber = 4)
      val badRow2 = badRowTemplate.copy(rowNumber = 5)
      val badRow3 = badRowTemplate.copy(rowNumber = 6)

      val result = service.validateStream(
        Seq(badRow1, badRow2, badRow3).iterator,
        headers,
        affinityGroupKeyInd,
        STF,
        maxErrorsAllowed = 10,
        maxRows = 10000,
        reliefNames = StubReliefsService.names
      )

      result.isRight mustBe true
      val rows = result.toOption.get._1
      rows.size mustBe 2
      rows.map(_.parsedRow.rowNumber) mustBe Seq(4, 5)
    }

    "return RowLimitExceeded when the processed row count exceeds the maxRows limit" in {
      val row1 = ParsedRow(rowNumber = 4, cells = Seq.empty)
      val row2 = ParsedRow(rowNumber = 5, cells = Seq.empty)

      val result = service.validateStream(
        Seq(row1, row2).iterator,
        headers,
        affinityGroupKeyInd,
        STF,
        maxErrorsAllowed = 25,
        maxRows = 1,
        reliefNames = StubReliefsService.names
      )
      result.isLeft mustBe true
      result.left.toOption.get._1 mustBe FileParseError.RowLimitExceeded(2, 1)
    }

    "successfully resolve the sh03 template type without returning InvalidTemplate" in {
      val row = ParsedRow(rowNumber = 4, cells = Seq.empty)

      val result = service.validateStream(
        Seq(row).iterator,
        headers,
        affinityGroupKeyAgent,
        SH03,
        maxErrorsAllowed = 25,
        maxRows = 10000,
        reliefNames = StubReliefsService.names
      )

      result.isRight mustBe true
    }

    "sort combined validation errors by their column index left-to-right" in {
      val row = ParsedRow(
        rowNumber = 4,
        cells = Seq(
          ParsedCell(columnIndex.find(StcColumns.sellerName).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.securitiesTarget).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressInUK).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.sellerAddressLine1).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.connectedPersons).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.applyingForRelief).getOrElse(-1), "yes"),
          ParsedCell(columnIndex.find(StcColumns.whatRelief).getOrElse(-1), ""),
          ParsedCell(columnIndex.find(StcColumns.whatTypeOfSecurities).getOrElse(-1), "shares"),
          ParsedCell(columnIndex.find(StcColumns.typeOfShares).getOrElse(-1), "")
        )
      )

      val result = service.validateStream(Seq(row).iterator, headers, affinityGroupKeyInd, STF, 25, 10000, reliefNames = StubReliefsService.names)

      result.isRight mustBe true
      val errors = result.toOption.get._1.head.validationErrors

      errors.size must be > 1

      val actualIndexes = errors.map(_.columnIndex)
      val expectedSortedIndexes = actualIndexes.sorted

      actualIndexes mustBe expectedSortedIndexes
    }
  }
}