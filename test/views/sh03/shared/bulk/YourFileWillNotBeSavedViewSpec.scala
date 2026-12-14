/*
 * Copyright 2025 HM Revenue & Customs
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

package views.sh03.shared.bulk

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.shared.bulk.routes
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.InDays
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.sh03.shared.bulk.YourFileWillNotBeSavedViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.shared.bulk.YourFileWillNotBeSavedView
import views.ViewBaseSpec

class YourFileWillNotBeSavedViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application = applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[YourFileWillNotBeSavedView]
  private val continueCall = Call("GET", "/check-your-answers")

  private def view(): Document = Jsoup.parse(
    viewInstance(YourFileWillNotBeSavedViewModel(InDays(25), continueCall))(fakeRequest, messages).body
  )

  "YourFileWillNotBeSavedView" - {
    val doc = view()

    "must have the correct title" in {
      doc.title mustBe "Your file will not be saved - Share buyback (SH03) - Tell us about a security transfer - GOV.UK"
    }

    "must have the correct heading" in {
      doc.select("h1").text() mustBe "Your file will not be saved"
    }

    "must have the correct body copy" in {
      val paragraphs = doc.select("main .govuk-body")
      paragraphs.get(0).text() mustBe "The rest of your submission will be saved as a draft, but you will need to upload your file again before submitting."
      paragraphs.get(1).text() mustBe "Your draft will be available to edit for 25 days."
    }

    "must have a Return to dashboard button that posts the form" in {
      doc.select("form").attr("action") mustBe routes.YourFileWillNotBeSavedController.onSubmit().url
      doc.select("form").attr("method").toLowerCase mustBe "post"
      doc.select("form .govuk-button").text() mustBe "Return to dashboard"
    }

    "must have a Continue my submission link to the check your answers page" in {
      val link = doc.select("form a.govuk-link")
      link.text() mustBe "Continue my submission"
      link.attr("href") mustBe continueCall.url
    }

    "must have a browser back link" in {
      val backLink = doc.select(".govuk-back-link")
      backLink.attr("href") mustBe "#"
      backLink.attr("data-module") mustBe "hmrc-back-link"
    }
  }
}
