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

package viewmodels.dashboard

import base.SpecBase
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.i18n.{Messages, MessagesApi}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.{SummaryList, SummaryListRow}
import uk.gov.hmrc.securitiestransferchargefrontend.models.{JourneyType, UserAnswers}
import uk.gov.hmrc.securitiestransferchargefrontend.models.shared.AgentReference
import uk.gov.hmrc.securitiestransferchargefrontend.models.stf.{AlfAddress, AlfConfirmedAddress, ConfirmableAddress, Country, DetailsOfThisTransfer, SecuritiesTarget, TaxRate}
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.shared.AgentReferencePage
import uk.gov.hmrc.securitiestransferchargefrontend.pages.stf.single.*
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.{DraftSummary, DraftSummaryList, DraftViewModel}

import java.time.{Clock, LocalDate}

class DraftSummaryStfSpec extends SpecBase with GuiceOneAppPerSuite {

  implicit private val messages: Messages = app.injector.instanceOf[MessagesApi].preferred(fakeRequest)

  private val uk = Country("United Kingdom", "GB")

  private val confirmedAddress = ConfirmableAddress(List("1 Confirmed Street", "Leeds"), "LS1 1AA", Some(uk))
  private val buyerAlfAddress  = AlfConfirmedAddress("audit-1", None, AlfAddress(List("2 Buyer Road", "York"), "YO1 1AA", uk))
  private val sellerAlfAddress = AlfConfirmedAddress("audit-2", None, AlfAddress(List("3 Seller Lane", "Hull"), "HU1 1AA", uk))
  private val target           = SecuritiesTarget("Target Ltd", Some("12345678"))
  private val transferDetails  = DetailsOfThisTransfer(numberOfShares = 1000, typeOfShares = "Ordinary", amountPaid = BigDecimal(2500), marketValue = Some(BigDecimal(3000.5)))
  private val chargingPoint    = LocalDate.of(2026, 3, 14)

  private def stfAnswers: UserAnswers = emptyUserAnswers.copy(journeyType = JourneyType.STF)

  private def withAll(answers: UserAnswers): UserAnswers =
    answers
      .set(AgentReferencePage, AgentReference(Some("AGENT-REF-1"))).success.value
      .set(ConfirmAddressPage, confirmedAddress).success.value
      .set(NameOfBuyerPage, "Bob Buyer").success.value
      .set(StfBuyersAddressPage, buyerAlfAddress).success.value
      .set(NameOfSellerPage, "Sam Seller").success.value
      .set(StfSellerAddressPage, sellerAlfAddress).success.value
      .set(ConnectedPersonsPage, true).success.value
      .set(ApplyingForReliefPage, false).success.value
      .set(WhatReliefAreYouApplyingForPage, "Group Relief").success.value
      .set(SecuritiesTargetPage, target).success.value
      .set(ChargingPointPage, chargingPoint).success.value
      .set(TaxRatePage, TaxRate.OneAndHalfPercent).success.value
      .set(PurchasingSharesPage, true).success.value
      .set(DetailsOfThisTransferPage, transferDetails).success.value
      .set(OtherSecuritiesTypePage, "Loan notes").success.value
      .set(AmountPaidForSecuritiesPage, BigDecimal(1234.56)).success.value
      .set(TotalMarketValuePage, BigDecimal(1000000)).success.value

  private val fullSummary: DraftSummary = DraftSummary.stfSummary(withAll(stfAnswers))

  private def build(summary: DraftSummary, affinityKey: String): Seq[(String, SummaryList)] =
    DraftSummaryList.build(summary, affinityKey, JourneyType.STF)

  private def headings(sections: Seq[(String, SummaryList)]): Seq[String] = sections.map(_._1)
  private def section(sections: Seq[(String, SummaryList)], headingKey: String): SummaryList =
    sections.collectFirst { case (h, list) if h == messages(headingKey) => list }
      .getOrElse(fail(s"No section with heading '${messages(headingKey)}'. Headings: ${headings(sections)}"))

  private def keyOf(row: SummaryListRow): String = row.key.content.asHtml.toString
  private def valueOf(row: SummaryListRow): String = row.value.content.asHtml.toString
  private def keys(list: SummaryList): Seq[String] = list.rows.map(keyOf)
  private def valueFor(list: SummaryList, messageKey: String): String =
    list.rows.find(keyOf(_) == messages(messageKey)).map(valueOf)
      .getOrElse(fail(s"No row with key '${messages(messageKey)}'. Keys: ${keys(list)}"))

  "DraftSummary.stfSummary" - {

    "must read every STF answer from the user answers" in {
      fullSummary mustBe DraftSummary(
        stfAgentReference              = Some(AgentReference(Some("AGENT-REF-1"))),
        stfConfirmedAddress            = Some(confirmedAddress),
        stfNameOfBuyer                 = Some("Bob Buyer"),
        stfBuyerAddress                = Some(buyerAlfAddress),
        stfNameOfSeller                = Some("Sam Seller"),
        stfSellerAddress               = Some(sellerAlfAddress),
        stfConnectedPersons            = Some(true),
        stfApplyingForRelief           = Some(false),
        stfWhatReliefAreYouApplyingFor = Some("Group Relief"),
        stfSecuritiesTarget            = Some(target),
        stfChargingPoint               = Some(chargingPoint),
        stfTaxRate                     = Some(TaxRate.OneAndHalfPercent),
        stfPurchasingShares            = Some(true),
        stfDetailsOfThisTransfer       = Some(transferDetails),
        stfOtherSecuritiesType         = Some("Loan notes"),
        stfAmountPaidForSecurities     = Some(BigDecimal(1234.56)),
        stfTotalMarketValue            = Some(BigDecimal(1000000))
      )
    }

    "must leave every field empty when nothing has been answered" in {
      DraftSummary.stfSummary(stfAnswers) mustBe DraftSummary()
    }

    "must be used by getSummary for an STF journey" in {
      val answers = withAll(stfAnswers)
      DraftSummary.getSummary(answers) mustBe DraftSummary.stfSummary(answers)
    }
  }

  "DraftSummaryList.build for STF" - {

    "must put individuals' and organisations' details under 'Your details', with no 'Buyer details' section" in {
      Seq("individual", "org").foreach { affinityKey =>
        headings(build(fullSummary, affinityKey)) mustBe Seq(
          messages("draft.yourDetails.heading"),
          messages("draft.sellerDetails.heading"),
          messages("draft.transferDetails.heading")
        )
      }
    }

    "must give agents separate 'Your details' and 'Buyer details' sections" in {
      headings(build(fullSummary, "agent")) mustBe Seq(
        messages("draft.yourDetails.heading"),
        messages("draft.buyerDetails.heading"),
        messages("draft.sellerDetails.heading"),
        messages("draft.transferDetails.heading")
      )
    }

    "must use a real message for every row key, for every affinity" in {
      Seq("individual", "org", "agent").foreach { affinityKey =>
        val rendered = build(fullSummary, affinityKey).flatMap(_._2.rows).map(keyOf)
        rendered must not be empty
        all(rendered) must not include "checkYourAnswers"
        all(rendered) must not include "Label"
      }
    }

    "agent reference" - {

      "must show the agent's reference" in {
        valueFor(section(build(fullSummary, "agent"), "draft.yourDetails.heading"), "agentReference.checkYourAnswersLabel") mustBe "AGENT-REF-1"
      }

      "must show 'not provided' to an agent who has not given a reference" in {
        val summary = fullSummary.copy(stfAgentReference = Some(AgentReference(None)))
        valueFor(section(build(summary, "agent"), "draft.yourDetails.heading"), "agentReference.checkYourAnswersLabel") mustBe messages("site.notProvided")
      }

      "must not show a reference row to a non-agent who has not given one" in {
        val summary = fullSummary.copy(stfAgentReference = None)
        keys(section(build(summary, "individual"), "draft.yourDetails.heading")) must not contain messages("agentReference.checkYourAnswersLabel")
      }
    }

    "buyer details" - {

      "must prefer the confirmed address over the address lookup address" in {
        val buyer = section(build(fullSummary, "agent"), "draft.buyerDetails.heading")
        valueFor(buyer, "agent.checkYourAnswers.buyerAddress") mustBe "1 Confirmed Street<br>Leeds<br>LS1 1AA<br>United Kingdom"
      }

      "must fall back to the address lookup address when there is no confirmed address" in {
        val summary = fullSummary.copy(stfConfirmedAddress = None)
        val buyer   = section(build(summary, "agent"), "draft.buyerDetails.heading")
        valueFor(buyer, "agent.checkYourAnswers.buyerAddress") mustBe "2 Buyer Road<br>York<br>YO1 1AA<br>United Kingdom"
      }

      "must leave out the country when the confirmed address has none" in {
        val summary = fullSummary.copy(stfConfirmedAddress = Some(confirmedAddress.copy(country = None)))
        val buyer   = section(build(summary, "agent"), "draft.buyerDetails.heading")
        valueFor(buyer, "agent.checkYourAnswers.buyerAddress") mustBe "1 Confirmed Street<br>Leeds<br>LS1 1AA"
      }

      "must escape HTML in address lines" in {
        val summary = fullSummary.copy(stfConfirmedAddress = Some(ConfirmableAddress(List("<b>Flat 1</b> & Co"), "LS1 1AA")))
        val buyer   = section(build(summary, "agent"), "draft.buyerDetails.heading")
        valueFor(buyer, "agent.checkYourAnswers.buyerAddress") mustBe "&lt;b&gt;Flat 1&lt;/b&gt; &amp; Co<br>LS1 1AA"
      }

      "must label the buyer address 'confirm address' for non-agents" in {
        // Both labels read "Address" in English, so check the value sits under the non-agent label.
        val yourDetails = section(build(fullSummary, "individual"), "draft.yourDetails.heading")
        valueFor(yourDetails, "checkYourAnswers.confirmAddress") mustBe "1 Confirmed Street<br>Leeds<br>LS1 1AA<br>United Kingdom"
      }

      "must show the buyer's name" in {
        valueFor(section(build(fullSummary, "agent"), "draft.buyerDetails.heading"), "agent.nameOfBuyer.checkYourAnswersLabel") mustBe "Bob Buyer"
      }

      "must have no buyer rows when neither name nor address is answered" in {
        val summary = fullSummary.copy(stfNameOfBuyer = None, stfConfirmedAddress = None, stfBuyerAddress = None)
        section(build(summary, "agent"), "draft.buyerDetails.heading").rows mustBe empty
      }
    }

    "seller details" - {

      "must use the agent labels for agents" in {
        val seller = section(build(fullSummary, "agent"), "draft.sellerDetails.heading")
        valueFor(seller, "agent.nameOfSeller.checkYourAnswersLabel") mustBe "Sam Seller"
        valueFor(seller, "agent.checkYourAnswers.sellerAddress") mustBe "3 Seller Lane<br>Hull<br>HU1 1AA<br>United Kingdom"
      }

      "must use the non-agent labels for individuals and organisations" in {
        Seq("individual", "org").foreach { affinityKey =>
          val seller = section(build(fullSummary, affinityKey), "draft.sellerDetails.heading")
          valueFor(seller, "nameOfSeller.checkYourAnswersLabel") mustBe "Sam Seller"
          valueFor(seller, "checkYourAnswers.sellerAddress") mustBe "3 Seller Lane<br>Hull<br>HU1 1AA<br>United Kingdom"
        }
      }
    }

    "transfer details" - {

      def transfer(affinityKey: String, summary: DraftSummary = fullSummary): SummaryList =
        section(build(summary, affinityKey), "draft.transferDetails.heading")

      "must show the answers in order, formatted, for an individual" in {
        val list = transfer("individual")
        list.rows.map(r => keyOf(r) -> valueOf(r)) mustBe Seq(
          messages("connectedPersons.checkYourAnswersLabel")             -> messages("site.yes"),
          messages("applyingForRelief.checkYourAnswersLabel")            -> messages("site.no"),
          messages("whatReliefAreYouApplyingFor.checkYourAnswersLabel")  -> "Group Relief",
          messages("transferDetails.businessName")                      -> "Target Ltd",
          messages("checkYourAnswers.companyCrn")                        -> "12345678",
          messages("chargingPoint.checkYourAnswersLabel")                -> "14 March 2026",
          messages("taxRate.checkYourAnswersLabel")                      -> messages("taxRate.oneAndHalf"),
          messages("individual.purchasingShares.checkYourAnswersLabel")  -> messages("site.yes"),
          messages("checkYourAnswers.numberOfShares")                    -> "1000",
          messages("checkYourAnswers.typeOfShares")                      -> "Ordinary",
          messages("checkYourAnswers.amountPaidForShares")               -> "£2,500",
          messages("checkYourAnswers.marketValueOfShares")               -> "£3,000.50",
          messages("otherSecuritiesType.checkYourAnswersLabel")          -> "Loan notes",
          messages("amountPaidForSecurities.checkYourAnswersLabel")      -> "£1,234.56",
          messages("totalMarketValue.checkYourAnswersLabel")             -> "£1,000,000"
        )
      }

      "must use the organisation labels for an organisation" in {
        val list = transfer("org")
        keys(list) must contain allOf (
          messages("org.connectedPersons.checkYourAnswersLabel"),
          messages("org.applyingForRelief.checkYourAnswersLabel"),
          messages("transferDetails.businessName"),
          messages("org.chargingPoint.checkYourAnswersLabel"),
          messages("org.purchasingShares.checkYourAnswersLabel"),
          messages("org.detailsOfThisTransfer.amountPaid.checkYourAnswersLabel"),
          messages("org.otherSecuritiesType.checkYourAnswersLabel"),
          messages("org.amountPaidForSecurities.checkYourAnswersLabel"),
          messages("org.totalMarketValue.checkYourAnswersLabel")
        )
        valueFor(list, "org.detailsOfThisTransfer.amountPaid.checkYourAnswersLabel") mustBe "£2,500"
      }

      "must use the agent labels for an agent" in {
        val list = transfer("agent")
        keys(list) must contain allOf (
          messages("agent.connectedPersons.checkYourAnswersLabel"),
          messages("agent.applyingForRelief.checkYourAnswersLabel"),
          messages("agent.whatReliefAreYouApplyingFor.checkYourAnswersLabel"),
          messages("transferDetails.businessName"),
          messages("agent.chargingPoint.checkYourAnswersLabel"),
          messages("agent.purchasingShares.checkYourAnswersLabel"),
          messages("checkYourAnswers.amountPaidForShares"),
          messages("agent.otherSecuritiesType.checkYourAnswersLabel"),
          messages("agent.amountPaidForSecurities.checkYourAnswersLabel"),
          messages("agent.totalMarketValue.checkYourAnswersLabel")
        )
      }

      "must show the half percent tax rate" in {
        valueFor(transfer("individual", fullSummary.copy(stfTaxRate = Some(TaxRate.HalfPercent))), "taxRate.checkYourAnswersLabel") mustBe messages("taxRate.half")
      }

      "must leave out the company number when there is none" in {
        val list = transfer("individual", fullSummary.copy(stfSecuritiesTarget = Some(target.copy(crn = None))))
        valueFor(list, "transferDetails.businessName") mustBe "Target Ltd"
        keys(list) must not contain messages("checkYourAnswers.companyCrn")
      }

      "must leave out the market value of shares when there is none" in {
        val list = transfer("individual", fullSummary.copy(stfDetailsOfThisTransfer = Some(transferDetails.copy(marketValue = None))))
        keys(list) must contain(messages("checkYourAnswers.amountPaidForShares"))
        keys(list) must not contain messages("checkYourAnswers.marketValueOfShares")
      }

      "must have no rows when nothing has been answered" in {
        transfer("individual", DraftSummary()).rows mustBe empty
      }
    }
  }

  "DraftViewModel.build for STF" - {

    "must drop sections that have no rows" in {
      val answers = stfAnswers.set(NameOfSellerPage, "Sam Seller").success.value
      val model   = DraftViewModel.build(answers, "individual", Clock.systemUTC(), draftTtlDays = 30)

      model.sections.map(_._1) mustBe Seq(messages("draft.sellerDetails.heading"))
    }

    "must always show an agent's 'Your details', with the reference as not provided" in {
      val answers = stfAnswers.set(NameOfSellerPage, "Sam Seller").success.value
      val model   = DraftViewModel.build(answers, "agent", Clock.systemUTC(), draftTtlDays = 30)

      model.sections.map(_._1) mustBe Seq(messages("draft.yourDetails.heading"), messages("draft.sellerDetails.heading"))
      valueFor(model.sections.head._2, "agentReference.checkYourAnswersLabel") mustBe messages("site.notProvided")
    }

    "must not fail on an STF draft with no answers" in {
      DraftViewModel.build(stfAnswers, "individual", Clock.systemUTC(), draftTtlDays = 30).sections mustBe empty
    }
  }
}
