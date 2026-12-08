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

package controllers.stf.shared

import base.SpecBase
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.agents.routes as agentRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.individuals.routes as individualRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.organisations.routes as orgRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.stf.shared.routes as stfSharedRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.stf.shared.BeforeYouStartView

class BeforeYouStartControllerSpec extends SpecBase {

  private lazy val onPageLoadRoute = stfSharedRoutes.BeforeYouStartController.onPageLoad().url
  private lazy val onSubmitRoute   = stfSharedRoutes.BeforeYouStartController.onSubmit().url

  // The URLs are built inside each test, once the application (and its route prefix) is running.
  private val affinities = Seq(
    (AffinityGroup.Individual,   "individual", () => individualRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad().url),
    (AffinityGroup.Organisation, "org",        () => orgRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad().url),
    (AffinityGroup.Agent,        "agent",      () => agentRoutes.HowToNotifyAboutSecuritiesTransferController.onPageLoad().url)
  )

  "BeforeYouStartController" - {

    affinities.foreach { case (affinityGroup, affinityKey, howManyTransfersUrl) =>

      s"for ${affinityGroup.toString}" - {

        "must return OK and the correct view for a GET" in {

          val application = applicationBuilder(affinityGroup = affinityGroup).build()

          running(application) {
            val request = FakeRequest(GET, onPageLoadRoute)
            val result  = route(application, request).value
            val view    = application.injector.instanceOf[BeforeYouStartView]

            status(result) mustEqual OK
            contentAsString(result) mustEqual view(affinityKey)(request, messages(application)).toString
          }
        }

        "must redirect to the How many transfers page on submit" in {

          val application = applicationBuilder(affinityGroup = affinityGroup).build()

          running(application) {
            val request = FakeRequest(POST, onSubmitRoute)
            val result  = route(application, request).value

            status(result) mustEqual SEE_OTHER
            redirectLocation(result).value mustEqual howManyTransfersUrl()
          }
        }
      }
    }

    "must be at /stf/before-you-start" in {
      onPageLoadRoute must endWith("/stf/before-you-start")
    }
  }
}
