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

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import play.api.test.CSRFTokenHelper.*
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.DeleteDraftView
import views.ViewBaseSpec

class DeleteDraftViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application =
    applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[DeleteDraftView]

  private val draftId = "STT-554345789"

  private val doc: Document = Jsoup.parse(
    viewInstance(draftId)(fakeRequest.withCSRFToken, messages).body
  )

  private val draftDetailsUrl = routes.DraftController.onPageLoad(draftId).url

  "The DeleteDraftView" - {

    "must have the correct title" in {
      doc.title() mustEqual "Are you sure you want to delete this draft? - " +
        s"${messages("reportAndPay.title")} - ${messages("site.govuk")}"
    }

    "must have a back link to the draft details page" in {
      doc.select(".govuk-back-link").attr("href") mustEqual draftDetailsUrl
    }

    "must render as an interruption panel" in {
      doc.select(".govuk-panel.govuk-panel--interruption").size() mustEqual 1
    }

    "must have the correct heading" in {
      doc.select("h1").text() mustEqual "Are you sure you want to delete this draft?"
    }

    "must show the submission ID in the body copy" in {
      doc.select(".govuk-panel__body p").text() mustEqual
        s"Submission $draftId will be permanently deleted. You cannot undo this."
    }

    "must have a 'Yes, delete draft' button that posts to the delete endpoint" in {
      val form = doc.select("form")
      form.attr("method").toUpperCase mustEqual "POST"
      form.attr("action") mustEqual routes.DeleteDraftController.onSubmit(draftId).url

      val button = doc.select("button#delete-draft")
      button.text() mustEqual "Yes, delete draft"
      button.hasClass("govuk-button--inverse") mustBe true
      button.attr("data-prevent-double-click") mustEqual "true"
    }

    "must have a 'No, keep draft' link back to the draft details page" in {
      val link = doc.select("a#keep-draft")
      link.text() mustEqual "No, keep draft"
      link.attr("href") mustEqual draftDetailsUrl
    }
  }
}
