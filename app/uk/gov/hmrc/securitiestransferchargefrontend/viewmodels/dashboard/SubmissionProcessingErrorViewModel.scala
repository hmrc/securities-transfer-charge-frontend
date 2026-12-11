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

package uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard

import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.submission.FailedSubmission

/*
 * STF drafts are deleted when the submission fails, so the user starts a new submission.
 * SH03 drafts are kept without the file, so the user goes back to the draft and uploads it again.
 */
final case class SubmissionProcessingErrorViewModel(
                                                     submissionId: String,
                                                     fileName: String,
                                                     nextStepKey: String,
                                                     buttonKey: String,
                                                     buttonCall: Call
                                                   )

object SubmissionProcessingErrorViewModel {

  def apply(failed: FailedSubmission): SubmissionProcessingErrorViewModel = {
    val submissionId = failed.submissionId.value
    val fileName     = failed.fileName.getOrElse("")

    failed.journeyType match {
      case JourneyType.STF =>
        SubmissionProcessingErrorViewModel(
          submissionId, fileName,
          nextStepKey = "submissionProcessingError.stf.p2",
          buttonKey   = "submissionProcessingError.stf.button",
          buttonCall  = routes.StartSubmissionController.startStf()
        )
      case JourneyType.SH03 =>
        SubmissionProcessingErrorViewModel(
          submissionId, fileName,
          nextStepKey = "submissionProcessingError.sh03.p2",
          buttonKey   = "submissionProcessingError.sh03.button",
          buttonCall  = routes.DraftController.onPageLoad(submissionId)
        )
    }
  }
}
