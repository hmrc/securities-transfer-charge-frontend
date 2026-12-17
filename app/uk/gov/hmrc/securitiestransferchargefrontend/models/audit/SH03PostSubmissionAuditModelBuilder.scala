/*
 * Copyright 2024 HM Revenue & Customs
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
import uk.gov.hmrc.securitiestransferchargefrontend.models.sh03.HowToNotifyAboutShareBuyback
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.*

import java.time.format.DateTimeFormatter

object SH03PostSubmissionAuditModelBuilder {

  private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

  def buildSubmissionAuditModel(
    declaration: SingleTransferDeclaration,
    agentDetails: Option[SingleTransferAgentDetails],
    sh03Requests: Seq[SingleTransferRequest],
    charges: Seq[StcChargeSuccess],
    transferMethod: HowToNotifyAboutShareBuyback,
    request: StcDataRequest[_],
    totalBatches: Int,
    totalTransfers: Int,
    currentBatch: Int,
    batchStartIndex: Int
  ): SH03PostSubmissionAuditModel = {

    val chargesByRecordId = charges.groupBy(_.recordId)

    val auditTransfers = sh03Requests.zipWithIndex.map { case (sh03Request, index) =>
      val transferNumber = batchStartIndex + index + 1

      SH03Transfer(
        transferNumber = transferNumber,
        transactionDetails = buildTransactionDetails(sh03Request),
        mainBuyerDetails = buildMainBuyerDetails(sh03Request),
        transferCharges = buildTransferCharges(transferNumber, chargesByRecordId.getOrElse(sh03Request.recordId, Seq.empty))
      )
    }

    val auditDetail = SH03PostSubmissionAuditDetail(
      declarantRole1 = declaration.role1.map(_.toString).getOrElse(""),
      declarantRole2 = declaration.role2.getOrElse(""),
      reference = agentDetails.flatMap(_.clientReference).getOrElse(""),
      declarantName = declaration.name,
      declarantAddressLine1 = declaration.addr1,
      declarantAddressLine2 = declaration.addr2.getOrElse(""),
      declarantAddressLine3 = declaration.addr3.getOrElse(""),
      declarantAddressLine4 = declaration.addr4.getOrElse(""),
      declarantPostcode = declaration.postcode,
      declarantCountry = declaration.country,
      affinityGroup = request.request.affinityGroup.toString,
      selfDeclarationAgent = declaration.selfDeclarationAgent.getOrElse(false),
      isCorrectInfo = declaration.isCorrectInfo,
      transferMethod = transferMethod.toString,
      subscriptionId = request.request.subscriptionId.value,
      submissionId = request.userAnswers.submissionId.value,
      credentialId = request.request.credentialId.value,
      totalBatches = totalBatches,
      totalTransfers = totalTransfers,
      currentBatch = currentBatch,
      versionNumber = 0,
      transfers = auditTransfers
    )

    SH03PostSubmissionAuditModel(auditDetail = auditDetail)
  }

  private def buildTransactionDetails(sh03Request: SingleTransferRequest): SH03TransactionDetails = {
    val txnDetails = sh03Request.transactionDetails
    
    SH03TransactionDetails(
      transactionType = 1,
      reasonForPurchase = txnDetails.reasonForPurchase.map(_.toString).getOrElse(""),
      typeOfSecurity = txnDetails.typeOfSecurity,
      numberOfShares = BigDecimal(txnDetails.numberOfShares),
      nominalValue = txnDetails.nominalValue.map(_.toString).getOrElse(""),
      marketValue = txnDetails.marketValue.getOrElse(BigDecimal(0)),
      qualifyAsTreasuryShares = txnDetails.qualifyAsTreasuryShares.getOrElse(false),
      maxPricePaid = txnDetails.maxPricePaid.getOrElse(BigDecimal(0)),
      minPricePaid = txnDetails.minPricePaid.getOrElse(BigDecimal(0)),
      originalChargingPoint = txnDetails.originalChargingPoint.format(dateFormatter),
      considerationActual = txnDetails.considerationActual,
      isConnectedPartiesTransactions = txnDetails.isConnectedPartiesTransactions,
      companyName = txnDetails.companyName,
      companyRegistrationNumber = txnDetails.companyRegistrationNumber.getOrElse(""),
      reliefClaimedName = txnDetails.reliefClaimedName.getOrElse(""),
      reliefPercentage = txnDetails.reliefPercentage.getOrElse(0)
    )
  }
  
  private def buildMainBuyerDetails(sh03Request: SingleTransferRequest): SH03MainBuyerDetails = {
    val buyerDetails = sh03Request.mainBuyerDetails
    
    SH03MainBuyerDetails(
      mainBuyerName = buyerDetails.buyerName,
      mainBuyerAddressLine1 = buyerDetails.addr1,
      mainBuyerAddressLine2 = buyerDetails.addr2.getOrElse(""),
      mainBuyerAddressLine3 = buyerDetails.addr3.getOrElse(""),
      mainBuyerAddressLine4 = buyerDetails.addr4.getOrElse(""),
      postcode = buyerDetails.postcode,
      country = buyerDetails.country,
      email = buyerDetails.email,
      uniqueId = buyerDetails.uniqueId.getOrElse(""),
      taxRate = getTaxRateValue(buyerDetails.taxRate),
      isPublicLimitedCompany = buyerDetails.isPLC.getOrElse(false)
    )
  }

  private def buildTransferCharges(transferNumber: Int, charges: Seq[StcChargeSuccess]): Seq[SH03TransferCharge] =
    charges.map { charge =>
      SH03TransferCharge(
        transferNumber = transferNumber,
        uniqueTransferReferenceNumber = charge.utrn,
        chargeAmount = charge.chargeAmount,
        chargeTypeDescription = charge.chargeTypeDescription,
        chargeReference = charge.chargeReference,
        chargeDueDate = charge.chargeDueDate
      )
    }

  private def getTaxRateValue(taxRate: BuyerTaxRate): Int = {
    taxRate match {
      case BuyerTaxRate.HalfPercent => 1
      case BuyerTaxRate.OneAndHalfPercent => 2
    }
  }
}