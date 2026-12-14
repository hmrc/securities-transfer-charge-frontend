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

package uk.gov.hmrc.securitiestransferchargefrontend.models.audit

import uk.gov.hmrc.securitiestransferchargefrontend.controllers.actions.requests.StcDataRequest
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.HowToNotifyAboutSecuritiesTransfer
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.*

import java.time.format.DateTimeFormatter

object STFPostSubmissionAuditModelBuilder {

  private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

  def buildSubmissionAuditModel(
    agentDetails: Option[SingleTransferAgentDetails],
    transfers: Seq[(SingleTransferRequest, Boolean)],
    charges: Seq[StcChargeSuccess],
    transferMethod: HowToNotifyAboutSecuritiesTransfer,
    request: StcDataRequest[_],
    totalBatches: Int,
    totalTransfers: Int,
    currentBatch: Int,
    batchStartIndex: Int
  ): STFPostSubmissionAuditModel = {

    val chargesByRecordId = charges.groupBy(_.recordId)

    val auditTransfers = transfers.zipWithIndex.map { case ((stfRequest, purchasingShares), index) =>
      val transferNumber = batchStartIndex + index + 1

      Transfer(
        transferNumber = transferNumber,
        mainBuyersDetails = buildMainBuyersDetails(stfRequest),
        mainSellerDetails = buildMainSellerDetails(stfRequest),
        transferDetails = buildTransferDetails(stfRequest, purchasingShares),
        transferCharges = buildTransferCharges(transferNumber, chargesByRecordId.getOrElse(stfRequest.recordId, Seq.empty))
      )
    }

    val auditDetail = STFPostSubmissionAuditDetail(
      transferMethod = transferMethod.toString,
      subscriptionId = request.request.subscriptionId.value,
      submissionId = request.userAnswers.submissionId.value,
      credentialId = request.request.credentialId.value,
      affinityGroup = request.request.affinityGroup.toString,
      totalBatches = totalBatches,
      totalTransfers = totalTransfers,
      currentBatch = currentBatch,
      versionNumber = 0,
      reference = agentDetails.flatMap(_.clientReference).getOrElse(""),
      transfers = auditTransfers
    )

    STFPostSubmissionAuditModel(auditDetail = auditDetail)
  }

  private def buildMainBuyersDetails(stfRequest: SingleTransferRequest): MainBuyersDetails = {
    val buyerDetails = stfRequest.mainBuyerDetails
    
    MainBuyersDetails(
      firstName = buyerDetails.buyerName,
      lastName = buyerDetails.buyerName,
      nino = buyerDetails.uniqueId.getOrElse(""),
      buyerCountry = buyerDetails.country,
      buyerAddressLine1 = buyerDetails.addr1,
      buyerAddressLine2 = buyerDetails.addr2.getOrElse(""),
      buyerAddressLine3 = buyerDetails.addr3.getOrElse(""),
      buyerAddressLine4 = buyerDetails.addr4.getOrElse(""),
      buyerAddressPostcode = buyerDetails.postcode
    )
  }

  private def buildMainSellerDetails(stfRequest: SingleTransferRequest): MainSellerDetails = {
    stfRequest.mainSellerDetails match {
      case Some(sellerDetails) =>
        val sellerCountry = sellerDetails.country
        val sellerInUk = sellerCountry.equalsIgnoreCase("UK") || sellerCountry.equalsIgnoreCase("GB")  || sellerCountry.equalsIgnoreCase("United Kingdom")

        MainSellerDetails(
          sellerName = sellerDetails.sellerName,
          sellerInUk = sellerInUk,
          sellerCountry = sellerCountry,
          sellerAddressLine1 = sellerDetails.addr1,
          sellerAddressLine2 = sellerDetails.addr2.getOrElse(""),
          sellerAddressLine3 = sellerDetails.addr3.getOrElse(""),
          sellerAddressLine4 = sellerDetails.addr4.getOrElse(""),
          sellerAddressPostcode = sellerDetails.postcode
        )
      case None =>
        MainSellerDetails(
          sellerName = "",
          sellerInUk = true,
          sellerCountry = "UK",
          sellerAddressLine1 = "",
          sellerAddressLine2 = "",
          sellerAddressLine3 = "",
          sellerAddressLine4 = "",
          sellerAddressPostcode = ""
        )
    }
  }

  private def buildTransferDetails(stfRequest: SingleTransferRequest, purchasingShares: Boolean): TransferDetails = {
    val txnDetails = stfRequest.transactionDetails
    
    TransferDetails(
      connectedPersons = txnDetails.isConnectedPartiesTransactions,
      taxRelief = txnDetails.reliefPercentage.isDefined,
      typeOfTaxRelief = txnDetails.reliefClaimedName.getOrElse(""),
      businessName = txnDetails.companyName,
      companyRegistrationNumber = txnDetails.companyRegistrationNumber.getOrElse(""),
      chargingPointDate = txnDetails.originalChargingPoint.format(dateFormatter),
      taxRate = getTaxRateValue(stfRequest.mainBuyerDetails.taxRate),
      buyerPurchasingShares = purchasingShares,
      typeOfSecurity = if(purchasingShares) "" else txnDetails.typeOfSecurity,
      numberOfShares = BigDecimal(txnDetails.numberOfShares),
      typeOfShares = if(purchasingShares) txnDetails.typeOfSecurity else "",
      amountPaid = txnDetails.considerationActual,
      marketValue = txnDetails.marketValue.getOrElse(BigDecimal(0))
    )
  }

  private def buildTransferCharges(transferNumber: Int, charges: Seq[StcChargeSuccess]): Seq[TransferCharges] =
    charges.map { charge =>
      TransferCharges(
        transferNumber = transferNumber,
        uniqueTransferReferenceNumber = charge.utrn,
        chargeAmount = charge.chargeAmount,
        chargeType = charge.chargeType,
        chargeTypeDescription = charge.chargeTypeDescription,
        chargeReference = charge.chargeReference,
        chargeDueDate = charge.chargeDueDate
      )
    }

  private def getTaxRateValue(taxRate: BuyerTaxRate): BigDecimal = {
    taxRate match {
      case BuyerTaxRate.HalfPercent => BigDecimal(0.5)
      case BuyerTaxRate.OneAndHalfPercent => BigDecimal(1.5)
    }
  }
}