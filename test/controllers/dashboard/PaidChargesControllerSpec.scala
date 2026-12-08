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

package controllers.dashboard

import base.SpecBase
import base.Fixtures.*
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.auth.core.AffinityGroup
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.dashboard.routes
import uk.gov.hmrc.securitiestransferchargefrontend.controllers.routes as appRoutes
import uk.gov.hmrc.securitiestransferchargefrontend.domain.SubmissionId
import uk.gov.hmrc.securitiestransferchargefrontend.models.search.SttSubmission
import uk.gov.hmrc.securitiestransferchargefrontend.services.DashboardService
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.PaidChargesViewModel
import uk.gov.hmrc.securitiestransferchargefrontend.views.html.dashboard.PaidChargesView

import scala.concurrent.Future

class PaidChargesControllerSpec extends SpecBase {

  private val subId = testSubmissionId.toString

  private val unpaidTransfer = readyToPaySttTransferTaxOnly.copy(utrn = "900459000001")
  private val paidTransfer = readyToPaySttTransferTaxOnly.copy(
    utrn = "900459000002",
    charges = Seq(buildTaxCharge("900459000002", false, true), buildLateFilingCharge("900459000002", true, false))
  )
  private val bulkSubmission: SttSubmission = singleSubmissionReadyToPay.copy(transfers = Seq(unpaidTransfer, paidTransfer))

  private def setUp(submission: Future[SttSubmission], affinityGroup: AffinityGroup = AffinityGroup.Individual) = {
    val dashboardService = mock[DashboardService]
    when(dashboardService.getSubmission(any(), any())(any())).thenReturn(submission)

    val application = applicationBuilder(userAnswers = Some(emptyUserAnswers), affinityGroup = affinityGroup)
      .overrides(bind[DashboardService].toInstance(dashboardService))
      .build()

    (application, dashboardService)
  }

  private def url(transferNumber: Int) = routes.PaidChargesController.onPageLoad(subId, transferNumber).url

  "PaidCharges Controller" - {

    Seq(AffinityGroup.Individual, AffinityGroup.Organisation, AffinityGroup.Agent).foreach { affinityGroup =>
      s"must return OK and the paid charges of the requested transfer for $affinityGroup" in {
        val (application, dashboardService) = setUp(Future.successful(bulkSubmission), affinityGroup)

        running(application) {
          val request = FakeRequest(GET, url(2))
          val result = route(application, request).value

          val view = application.injector.instanceOf[PaidChargesView]
          val viewModel = PaidChargesViewModel.build(subId, 2, paidTransfer)(messages(application))

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(viewModel)(request, messages(application)).toString
          verify(dashboardService).getSubmission(any(), eqTo(SubmissionId(subId)))(any())
        }
      }
    }

    "must redirect to the transfer when none of its charges have been paid" in {
      val (application, _) = setUp(Future.successful(bulkSubmission))

      running(application) {
        val result = route(application, FakeRequest(GET, url(1))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.TransferDetailsController.onPageLoad(subId, 1).url
      }
    }

    "must redirect to Journey Recovery when the transfer number is not in the submission" in {
      val (application, _) = setUp(Future.successful(bulkSubmission))

      running(application) {
        val result = route(application, FakeRequest(GET, url(3))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual appRoutes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for transfer 0" in {
      val (application, _) = setUp(Future.successful(bulkSubmission))

      running(application) {
        val result = route(application, FakeRequest(GET, url(0))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual appRoutes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must fail when the submission cannot be retrieved" in {
      val (application, _) = setUp(Future.failed(new RuntimeException("search failed")))

      running(application) {
        val result = route(application, FakeRequest(GET, url(1))).value

        whenReady(result.failed) { _.getMessage mustEqual "search failed" }
      }
    }
  }
}
