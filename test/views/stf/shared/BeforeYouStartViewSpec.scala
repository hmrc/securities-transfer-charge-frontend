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

package views.stf.shared

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.routes as stfSharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.stf.shared.BeforeYouStartView
import views.ViewBaseSpec

import scala.jdk.CollectionConverters.*

class BeforeYouStartViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application =
    applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[BeforeYouStartView]

  private def view(affinityKey: String): Document =
    Jsoup.parse(viewInstance(affinityKey)(fakeRequest, messages).body)

  private object ExpectedContent {
    val title    = "Before you start - Tell us about a securities transfer - Securities Transfers Charge - GOV.UK"
    val caption  = "Tell us about a securities transfer"
    val heading  = "Before you start"
    val p1       = "Use this online service to report a securities transfer and pay any tax due. You do not need to send us a stock transfer form."
    val p2       = "How to use the service:"
    val step3    = "Download a digital confirmation of your submission containing details of each transfer, use it to confirm they have been reported to HMRC and the tax paid."

    val step1: Map[String, String] = Map(
      "agent"      -> "Tell us about the transfer - this includes information about the buyer, seller, the securities and the consideration.",
      "org"        -> "Tell us about the transfer - this includes information about the seller, the securities and the consideration.",
      "individual" -> "Tell us about the transfer - this includes information about the seller, how much you paid for the securities, and the type of securities."
    )

    val step2: Map[String, String] = Map(
      "agent"      -> "Pay the tax due within 30 days of the charging point. Once payment has processed, transfer reference numbers will be issued for each transfer, for example STT-1234567890.",
      "org"        -> "Pay any tax due within 30 days of the charging point. Once payment has been processed, transfer reference numbers will be issued for each transfer, for example, STT-1234567890.",
      "individual" -> "Pay any tax due within 30 days of the charging point. Once payment has been processed, transfer reference numbers will be issued for each transfer, for example, STT-1234567890."
    )
  }

  "The STF BeforeYouStartView" - {

    Seq("individual" -> "an individual", "org" -> "an organisation", "agent" -> "an agent").foreach { case (affinityKey, who) =>

      s"for $who" - {

        val doc = view(affinityKey)

        "must have the correct title" in {
          doc.title mustBe ExpectedContent.title
        }

        "must have the correct caption" in {
          doc.select("main .govuk-caption-l").text() mustBe ExpectedContent.caption
        }

        "must have the correct heading" in {
          doc.select("h1").text() mustBe ExpectedContent.heading
        }

        "must have the correct paragraphs" in {
          doc.select("main p.govuk-body").asScala.map(_.text).toList.take(2) mustBe List(ExpectedContent.p1, ExpectedContent.p2)
        }

        "must list the steps for this affinity, in order" in {
          doc.select("main ol.govuk-list--number li").asScala.map(_.text).toList mustBe
            List(ExpectedContent.step1(affinityKey), ExpectedContent.step2(affinityKey), ExpectedContent.step3)
        }

        "must show the steps straight after the 'how to use the service' paragraph" in {
          doc.select("main p.govuk-body, main ol").asScala.map(_.tagName).toList.take(3) mustBe List("p", "p", "ol")
        }

        "must not show any message keys" in {
          doc.select("main").text() must not include "beforeYouStart"
        }

        "must have a back link that goes to the previous page" in {
          val backLink = doc.select(".govuk-back-link")
          backLink.size() mustBe 1
          backLink.attr("href") mustBe "#"
        }

        "must submit to the STF before you start page" in {
          doc.select("form").attr("action") mustBe stfSharedRoutes.BeforeYouStartController.onSubmit().url
        }

        "must have a continue button" in {
          doc.select(".govuk-button").first().text() mustBe messages("site.continue")
        }

        "must have a return to dashboard link" in {
          val link = doc.select(".govuk-button-group a.govuk-link").first()
          link.text() mustBe messages("return-to-dashboard.link")
          link.attr("href") mustBe dashboardRoutes.DashboardController.onPageLoad().url
        }
      }
    }
  }
}
