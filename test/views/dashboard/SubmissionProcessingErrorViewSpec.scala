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
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.FailedSubmission
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.SubmissionProcessingErrorViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.SubmissionProcessingErrorView
import views.ViewBaseSpec

import scala.jdk.CollectionConverters.*

class SubmissionProcessingErrorViewSpec extends ViewBaseSpec {

  override def fakeApplication(): Application = applicationBuilder().build()

  private val viewInstance = app.injector.instanceOf[SubmissionProcessingErrorView]

  private def view(journeyType: JourneyType): Document = Jsoup.parse(
    viewInstance(SubmissionProcessingErrorViewModel(
      FailedSubmission(SubmissionId("STT-100000001"), journeyType, 4, 4, Some("upload.xlsx"))
    ))(fakeRequest, messages).body
  )

  private def paragraphs(doc: Document) = doc.select("main p.govuk-body").eachText().asScala.toSeq

  private def viewWithFileName(fileName: String): Document = Jsoup.parse(
    viewInstance(SubmissionProcessingErrorViewModel(
      FailedSubmission(SubmissionId("STT-100000001"), JourneyType.SH03, 4, 4, Some(fileName))
    ))(fakeRequest, messages).body
  )

  "SubmissionProcessingErrorView" - {

    Seq(JourneyType.STF, JourneyType.SH03).foreach { journeyType =>

      s"for ${journeyType.value}" - {

        val doc = view(journeyType)

        "must have the correct title" in {
          doc.title mustBe "Your submission was not processed - Report and pay for a securities transfer - GOV.UK"
        }

        "must have the correct heading" in {
          doc.select("h1").text() mustBe "Your submission was not processed"
        }

        "must say the submission was not processed" in {
          paragraphs(doc).head mustBe "Submission STT-100000001 was not processed correctly, your transfers have not been reported to HMRC."
        }

        "must have a back link that goes to the previous page" in {
          val backLink = doc.select(".govuk-back-link")
          backLink.size() mustBe 1
          backLink.attr("href") mustBe "#"
        }

        "must show the file name in bold" in {
          doc.select("main p.govuk-body strong").text() mustBe "upload.xlsx"
        }

        "must have a Return to dashboard link" in {
          val link = doc.select("#return-to-dashboard")
          link.text() mustBe "Return to dashboard"
          link.attr("href") mustBe routes.DashboardController.onPageLoad().url
        }
      }
    }

    "for STF" - {

      val doc = view(JourneyType.STF)

      "must tell the user to create a new submission and upload the file again" in {
        paragraphs(doc)(1) mustBe "You must create a new submission and upload your file upload.xlsx again."
      }

      "must have a Create new submission button that starts a new STF submission" in {
        val button = doc.select("#next-step")
        button.text() mustBe "Create new submission"
        button.hasClass("govuk-button") mustBe true
        button.attr("href") mustBe routes.StartSubmissionController.startStf().url
      }
    }

    "for SH03" - {

      val doc = view(JourneyType.SH03)

      "must tell the user the draft is saved and they need to upload the file again" in {
        paragraphs(doc)(1) mustBe "Your submission is saved as a draft, you will need to upload file upload.xlsx again and submit it."
      }

      "must have a Go to draft button that opens the draft" in {
        val button = doc.select("#next-step")
        button.text() mustBe "Go to draft"
        button.hasClass("govuk-button") mustBe true
        button.attr("href") mustBe routes.DraftController.onPageLoad("STT-100000001").url
      }
    }

    "must show a long file name in full and let it wrap onto the next line" in {
      val longName = "a-very-long-bulk-upload-file-name-with-no-spaces-to-wrap-at-" + ("x" * 150) + ".xlsx"
      val doc      = viewWithFileName(longName)
      val p2       = doc.select("main p.govuk-body").get(1)

      p2.select("strong").text() mustBe longName
      p2.hasClass("govuk-!-text-break-word") mustBe true
    }

    "must escape HTML in the file name" in {
      val doc = viewWithFileName("<script>alert(1)</script>.xlsx")
      doc.select("main script").size() mustBe 0
      doc.select("main p.govuk-body strong").text() mustBe "<script>alert(1)</script>.xlsx"
    }
  }
}
