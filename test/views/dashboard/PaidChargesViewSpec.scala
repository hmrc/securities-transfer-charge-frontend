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

package views.dashboard

import base.Fixtures
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PaidChargesViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.PaidChargesView
import views.ViewBaseSpec

import scala.jdk.CollectionConverters.*

class PaidChargesViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application = applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[PaidChargesView]
  private val utrn = Fixtures.testUtrn
  private val subId = Fixtures.testSubmissionId.toString

  private val transfer = Fixtures.readyToPaySttTransferTaxOnly.copy(
    charges = Seq(
      Fixtures.buildTaxCharge(utrn, false, true),
      Fixtures.buildLateFilingCharge(utrn, true, true),
      Fixtures.buildLatePaymentCharge(utrn, true, false)
    )
  )

  private def view(transferNumber: Int = 1): Document =
    Jsoup.parse(viewInstance(PaidChargesViewModel.build(subId, transferNumber, transfer))(fakeRequest, messages).body)

  "PaidChargesView" - {

    "have the correct page title and heading" in {
      val doc = view()
      doc.title mustBe s"${messages("paidCharges.title")} - ${messages("reportAndPay.title")} - ${messages("site.govuk")}"
      doc.select("h1").text mustBe "Paid charges"
    }

    "have breadcrumbs back to the dashboard, submissions, the submission and the transfer" in {
      val links = view(transferNumber = 3).select(".govuk-breadcrumbs__link").asScala.toSeq
      links.map(_.text) mustBe Seq(
        messages("breadcrumbs.dashboard"),
        messages("breadcrumbs.submissions"),
        messages("transferDetails.breadcrumb.submission", subId),
        "Transfer 3"
      )
      links.map(_.attr("href")) mustBe Seq(
        routes.DashboardController.onPageLoad().url,
        routes.SubmissionsController.onPageLoad().url,
        routes.SubmissionDetailsController.onPageLoad(subId).url,
        routes.TransferDetailsController.onPageLoad(subId, 3).url
      )
    }

    "not show a back link" in {
      view().select(".govuk-back-link").size mustBe 0
    }

    "show a table of the paid charges only" in {
      val doc = view()
      doc.select("thead th").asScala.map(_.text) mustBe Seq("Charge type", "Amount paid")
      doc.select("tbody tr").asScala.map(_.select("th, td").asScala.map(_.text).toSeq) mustBe Seq(
        Seq("Tax on transfer", "£123.45"),
        Seq("Late filing penalty", "£123.45")
      )
    }

    "show each charge type as a bold row header" in {
      val headers = view().select("tbody tr > :first-child").asScala.toSeq
      headers.map(_.tagName) mustBe Seq("th", "th")
      headers.map(_.attr("scope")) mustBe Seq("row", "row")
      headers.foreach(_.hasClass("govuk-table__header") mustBe true)
    }

    "have a link back to the transfer" in {
      val link = view(transferNumber = 2).select("#return-to-transfer")
      link.text mustBe "Return to Transfer 2"
      link.attr("href") mustBe routes.TransferDetailsController.onPageLoad(subId, 2).url
    }
  }
}
