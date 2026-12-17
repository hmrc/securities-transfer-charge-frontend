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
import uk.gov.hmrc.securitiestransferchargefrontend.models.NormalMode
import uk.gov.hmrc.securitiestransferchargefrontend.forms.sh03.shared.DetailsOfThisSharePurchaseFormProvider
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.sh03.organisations.single.DetailsOfThisSharePurchaseView
import views.ViewBaseSpec


class DetailsOfThisSharePurchaseViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application =
    applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[DetailsOfThisSharePurchaseView]
  private val formProvider = new  DetailsOfThisSharePurchaseFormProvider()
  private val testBackLinkRoute: Call = Call("GET", "/back-link")

  private val form = formProvider(affinityKey = affinityGroupKeyOrg)

  def view(): Document = Jsoup.parse(
    viewInstance(form, NormalMode, testBackLinkRoute)(fakeRequest, messages).body
  )

  object ExpectedContent {
    val title: String = messages("org.sh03.detailsOfSharePurchase.title")
    val heading: String = messages("org.sh03.detailsOfSharePurchase.heading")
    val saveAndContinue: String = messages("site.save-and-continue.button")
    val saveAndReturn: String = messages("site.save-and-return.button")
    val numberOfShares: String = messages("org.sh03.detailsOfSharePurchase.numberOfShares")
    val typeOfShares: String = messages("org.sh03.detailsOfSharePurchase.typeOfShares")
  }

  "The DetailsOfThisSharePurchase" - {

    "render view" - {

      val doc = view()

      "have the correct title" in {
        doc.title() must include(ExpectedContent.title)
      }

      "have the correct heading" in {
        doc.select("h1").text() must include(ExpectedContent.heading)
      }

      "have the correct input text " in {
        doc.select(".govuk-label").text()  must include(ExpectedContent.numberOfShares)
        doc.select(".govuk-label").text()  must include(ExpectedContent.typeOfShares)
        doc.select(".govuk-label").eachText() mustBe java.util.List.of(
          "Number of shares",
          "Type or class of shares",
          "Nominal value of each share in pounds"
        )
      }

      "have a pound prefix on the nominal value input only" in {
        doc.select(".govuk-input__prefix").size() mustBe 1
        doc.select(".govuk-input__prefix").text() mustBe "£"
        doc.select(".govuk-input__wrapper input").attr("name") mustBe "nominalValue"
      }

      "not show the amount paid or market value inputs" in {
        doc.select("input[name=amountPaid]").size() mustBe 0
        doc.select("input[name=marketValue]").size() mustBe 0
      }

      "not restrict the money input to whole numbers, so a decimal point can be typed on mobile" in {
        val input = doc.select("input[name=nominalValue]")
        input.attr("inputmode") must not be "numeric"
        input.hasAttr("pattern") mustBe false
      }

      "have a save and continue button" in {
        doc.select(".govuk-button").first().text() mustBe ExpectedContent.saveAndContinue
      }

      "have a save and return button" in {
        doc.select(".govuk-button--secondary").text() mustBe ExpectedContent.saveAndReturn
      }
    }

  }
}
