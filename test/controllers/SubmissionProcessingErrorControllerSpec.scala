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

package controllers

import base.SpecBase
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType
import uk.gov.hmrc.securitiestransferchargefrontend.models.JourneyType.{SH03, STF}
import uk.gov.hmrc.securitiestransferchargefrontend.models.UserAnswers
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes as dashboardRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.agents.single.routes as sh03AgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.sh03.organisations.single.routes as sh03OrgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.agents.single.routes as stfAgentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.single.routes as stfIndividualRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.single.routes as stfOrgRoutes

class SubmissionProcessingErrorControllerSpec extends SpecBase {

  private def answersFor(journeyType: JourneyType): UserAnswers =
    UserAnswers.empty(testUserId)(testGroupIdentifier)(submissionId)(journeyType)

  private val cases = Seq(
    (STF,  AffinityGroup.Individual,   () => stfIndividualRoutes.CheckYourAnswersController.onPageLoad().url),
    (STF,  AffinityGroup.Organisation, () => stfOrgRoutes.CheckYourAnswersController.onPageLoad().url),
    (STF,  AffinityGroup.Agent,        () => stfAgentRoutes.CheckYourAnswersController.onPageLoad().url),
    (SH03, AffinityGroup.Organisation, () => sh03OrgRoutes.CheckYourAnswersController.onPageLoad().url),
    (SH03, AffinityGroup.Agent,        () => sh03AgentRoutes.CheckYourAnswersController.onPageLoad().url)
  )

  "SubmissionProcessingErrorController" - {

    cases.foreach { case (journeyType, affinity, cyaUrlFor) =>

      s"$journeyType $affinity system failure must show the page with a Continue submission button and a back link to Check your answers" in {
        val application = applicationBuilder(userAnswers = Some(answersFor(journeyType)), affinityGroup = affinity).build()
        running(application) {
          val cyaUrl = cyaUrlFor()
          val result = route(application, FakeRequest(GET, routes.SubmissionProcessingErrorController.onSystemFailure().url)).value
          status(result) mustEqual OK
          val body = contentAsString(result)
          body must include(submissionId.value)
          body must include("Continue submission")
          body must include(s"""href="$cyaUrl"""")
          body must not include "Go to draft"
        }
      }

      s"$journeyType $affinity validation failure must show the page with a Go to draft button to the draft and a back link to Check your answers" in {
        val application = applicationBuilder(userAnswers = Some(answersFor(journeyType)), affinityGroup = affinity).build()
        running(application) {
          val cyaUrl = cyaUrlFor()
          val result = route(application, FakeRequest(GET, routes.SubmissionProcessingErrorController.onValidationFailure().url)).value
          status(result) mustEqual OK
          val body = contentAsString(result)
          body must include(submissionId.value)
          body must include("Go to draft")
          body must include(s"""href="${dashboardRoutes.DraftController.onPageLoad(submissionId.value).url}"""")
          body must include(s"""href="$cyaUrl"""")
          body must not include "Continue submission"
        }
      }
    }
  }
}
