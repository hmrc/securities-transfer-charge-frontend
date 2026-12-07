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

package views.sh03.shared

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.routes as sh03SharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardroutes
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.shared.BeforeYouStartView
import views.ViewBaseSpec

import scala.jdk.CollectionConverters.*

class BeforeYouStartViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application =
    applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[BeforeYouStartView]

  def view(): Document =
    Jsoup.parse(
      viewInstance()(fakeRequest, messages).body
    )

  object ExpectedContent {
    val title    = "Before you start"
    val heading  = "Before you start"
    val p1       = "Use this online service to report the purchase of a limited company’s own shares. You do not need to send us a Companies House SH03 form. You also do not need to report the purchase if the company is a Qualifying Asset Holding Company and the conditions for exemption are met."
    val p2       = "How to report a purchase or share buyback:"
    val step1    = "Tell us about the company, the consideration, and if the company is applying for a relief."
    val step2    = "Pay the tax due within 30 days of the charging point."
    val p3       = "Once your payment has been processed, a transfer reference number will be generated for each purchase of shares. Use this to confirm the buyback has been reported to HMRC and the tax paid."
    val continue: String          = messages("site.continue")
    val returnToDashboard: String = messages("return-to-dashboard.link")
  }

  "The BeforeYouStartView" - {

    "render view" - {

      val beforeYouStartView = view()

      "have the correct title" in {
        beforeYouStartView.title must include(ExpectedContent.title)
        beforeYouStartView.title must include(messages("sh03.section.name").trim)
      }

      "have the correct heading" in {
        beforeYouStartView.select("h1").text() mustBe ExpectedContent.heading
      }

      "display the correct paragraphs" in {
        beforeYouStartView.paras.take(3) mustBe List(ExpectedContent.p1, ExpectedContent.p2, ExpectedContent.p3)
      }

      "display the steps as a numbered list" in {
        val steps = beforeYouStartView.select("main ol.govuk-list--number li").asScala.map(_.text).toList
        steps mustBe List(ExpectedContent.step1, ExpectedContent.step2)
      }

      "show the steps after the 'how to report' paragraph and before the last paragraph" in {
        val main  = beforeYouStartView.select("main").first()
        val order = main.select("p.govuk-body, ol").asScala.map(e => e.tagName -> e.text).toList.take(4)
        order.map(_._1) mustBe List("p", "p", "ol", "p")
      }

      "not show any message keys" in {
        beforeYouStartView.select("main").text() must not include "beforeYouStart"
      }

      "have a continue button" in {
        val button = beforeYouStartView.select(".govuk-button").first()
        button.text() mustBe ExpectedContent.continue
      }

      "submits to the correct endpoint" in {
        val form = beforeYouStartView.select("form")
        form.attr("action") mustBe sh03SharedRoutes.BeforeYouStartController.onSubmit().url
      }

      "have a return to dashboard link" in {
        val link = beforeYouStartView.select(".govuk-button-group a.govuk-link").first()

        link.text() mustBe ExpectedContent.returnToDashboard
        link.attr("href") mustBe dashboardroutes.DashboardController.onPageLoad().url
      }
    }
  }
}
