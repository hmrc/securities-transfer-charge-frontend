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

package views.submission

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.submission.{SubmissionSystemFailureView, SubmissionValidationFailureView}
import views.ViewBaseSpec

import scala.jdk.CollectionConverters.*

class SubmissionProcessingErrorViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application = applicationBuilder().build()

  private val systemView = app.injector.instanceOf[SubmissionSystemFailureView]
  private val validationView = app.injector.instanceOf[SubmissionValidationFailureView]

  private val id = "STT-123456789"
  private val cya = Call("GET", "/stf/check-your-answers")
  private val draft = Call("GET", s"/draft-submission/$id")

  private val notProcessed = s"Submission $id was not processed correctly, your transfer has not been reported to HMRC."

  private def system: Document = Jsoup.parse(systemView(id, cya)(fakeRequest, messages).body)
  private def validation: Document = Jsoup.parse(validationView(id, draft, cya)(fakeRequest, messages).body)

  "SubmissionSystemFailureView" - {
    val doc = system
    "has the correct title" in { doc.title() mustBe "Your submission was not processed - Report and pay for a securities transfer - GOV.UK" }
    "has the correct heading" in { doc.select("h1").text() mustBe "Your submission was not processed" }
    "has the correct body copy" in {
      val paras = doc.select(".govuk-body").eachText()
      paras must contain(notProcessed)
      paras must contain("Your submission is saved as a draft, you will need to submit it again.")
    }
    "has a Continue submission button to Check your answers" in {
      val button = doc.select("a.govuk-button")
      button.text() mustBe "Continue submission"
      button.attr("href") mustBe cya.url
    }
    "has a Return to dashboard link" in {
      val link = doc.select("a.govuk-link").asScala.find(_.text() == "Return to dashboard").value
      link.attr("href") mustBe dashboardRoutes.DashboardController.onPageLoad().url
    }
    "has the button and the Return to dashboard link side by side in a button group" in {
      val group = doc.select("div.govuk-button-group")
      group.select("a.govuk-button").text() mustBe "Continue submission"
      group.select("a.govuk-link").text() mustBe "Return to dashboard"
    }
    "has a back link to Check your answers" in { doc.select(".govuk-back-link").attr("href") mustBe cya.url }
  }

  "SubmissionValidationFailureView" - {
    val doc = validation
    "has the correct title" in { doc.title() mustBe "Your submission was not processed - Report and pay for a securities transfer - GOV.UK" }
    "has the correct heading" in { doc.select("h1").text() mustBe "Your submission was not processed" }
    "has the correct body copy" in {
      val paras = doc.select(".govuk-body").eachText()
      paras must contain(notProcessed)
      paras must contain("Your submission is saved as a draft. Contact HMRC to submit it again.")
    }
    "has a Go to draft button to the draft" in {
      val button = doc.select("a.govuk-button")
      button.text() mustBe "Go to draft"
      button.attr("href") mustBe draft.url
    }
    "has a Return to dashboard link" in {
      doc.select("a.govuk-link").asScala.exists(_.text() == "Return to dashboard") mustBe true
    }
    "has the button and the Return to dashboard link side by side in a button group" in {
      val group = doc.select("div.govuk-button-group")
      group.select("a.govuk-button").text() mustBe "Go to draft"
      group.select("a.govuk-link").text() mustBe "Return to dashboard"
    }
    "has a back link to Check your answers" in { doc.select(".govuk-back-link").attr("href") mustBe cya.url }
  }
}
