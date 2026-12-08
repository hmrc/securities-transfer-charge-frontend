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

  // Content from STOSB-2664 (agent), STOSB-2665 (business) and STOSB-2666 (individual).
  private object ExpectedContent {
    val title    = "Before you start - Tell us about a securities transfer - Securities Transfers Charge - GOV.UK"
    val caption  = "Tell us about a securities transfer"
    val heading  = "Before you start"
    val p1       = "Use this online service to report a securities transfer and pay any tax due. You do not need to send us a stock transfer form."
    val p2       = "How to report a transfer:"
    val step2    = "Pay the tax due within 30 days of the charging point."
    val p3       = "Once your payment has been processed, a transfer reference number will be generated for each transfer. Use this to confirm the transfers have been reported to HMRC and the tax paid."

    val step1: Map[String, String] = Map(
      "individual" -> "Tell us about the securities being transferred. This includes how much you paid (the consideration), the type of securities and if you’re applying for a relief.",
      "org"        -> "Tell us about the seller and the securities being transferred. This includes the consideration, type of securities and if the business is applying for a relief.",
      "agent"      -> "Tell us about the buyer, seller, and the securities. This includes the consideration, type of securities and if the buyer is applying for a relief."
    )
  }

  "The STF BeforeYouStartView" - {

    Seq("individual" -> "an individual", "org" -> "an organisation", "agent" -> "an agent").foreach { case (affinityKey, who) =>

      s"for $who" - {

        val doc = view(affinityKey)

        "must have the correct title" in {
          doc.title mustBe ExpectedContent.title.replace("Securities Transfers Charge", messages("service.name"))
        }

        "must have the correct caption" in {
          doc.select("main .govuk-caption-l").text() mustBe ExpectedContent.caption
        }

        "must have the correct heading" in {
          doc.select("h1").text() mustBe ExpectedContent.heading
        }

        "must have the correct paragraphs" in {
          doc.paras.take(3) mustBe List(ExpectedContent.p1, ExpectedContent.p2, ExpectedContent.p3)
        }

        "must list the steps for this affinity, in order" in {
          doc.select("main ol.govuk-list--number li").asScala.map(_.text).toList mustBe
            List(ExpectedContent.step1(affinityKey), ExpectedContent.step2)
        }

        "must have a back link to the dashboard" in {
          doc.select(".govuk-back-link").attr("href") mustBe dashboardRoutes.DashboardController.onPageLoad().url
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
