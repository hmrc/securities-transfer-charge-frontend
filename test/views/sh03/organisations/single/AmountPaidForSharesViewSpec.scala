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

package views.sh03.organisations.single

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.Application
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.AmountPaidForSharesFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.models.NormalMode
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.organisations.single.AmountPaidForSharesView
import views.ViewBaseSpec

class AmountPaidForSharesViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application =
    applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[AmountPaidForSharesView]
  private val formProvider = new AmountPaidForSharesFormProvider()
  private val testBackLinkRoute: Call = Call("GET", "/back-link")

  private val form = formProvider(affinityGroupKeyOrg)

  def view(): Document = Jsoup.parse(
    viewInstance(form, NormalMode, testBackLinkRoute)(fakeRequest, messages).body
  )

  "The AmountPaidForSharesView" - {

    "when rendered without errors" - {

      val doc = view()

      "have the correct title" in {
        doc.title() mustBe "How much did the buyer pay for the shares? - Share buyback (SH03) - Tell us about a security transfer - GOV.UK"
      }

      "have the correct heading" in {
        doc.select("h1").text() mustBe "How much did the buyer pay for the shares?"
      }

      "have the correct body paragraphs" in {
        val paragraphs = doc.select("main p.govuk-body")
        paragraphs.get(0).text() mustBe "Enter the total amount of consideration given in exchange for the shares."
        paragraphs.get(1).text() mustBe "You do not need to provide details about conversion or exchange rates, or how valuations of non-monetary items were reached."
      }

      "have the example text above the input" in {
        doc.select(".govuk-hint").text() mustBe "For example, £600 or £193.54"
      }

      "have a pound prefix on the input" in {
        doc.select(".govuk-input__prefix").text() mustBe "£"
      }

      "have a back link" in {
        doc.select(".govuk-back-link").attr("href") mustBe testBackLinkRoute.url
      }

      "not restrict the money input to whole numbers, so a decimal point can be typed on mobile" in {
        val input = doc.select("input[name=value]")
        input.attr("inputmode") must not be "numeric"
        input.hasAttr("pattern") mustBe false
      }

      "have a save and continue button" in {
        doc.select(".govuk-button").first().text() mustBe "Save and continue"
      }

      "have a save and return button" in {
        doc.select(".govuk-button--secondary").text() mustBe messages("site.save-and-return.button")
      }
    }
  }
}
