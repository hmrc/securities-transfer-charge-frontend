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

package pages.sh03

import base.SpecBase
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.{ConnectedPersonsPage, TotalMarketValuePage}

class ConnectedPersonsPageSpec extends AnyFreeSpec with Matchers with SpecBase {

  "ConnectedPersonsPage" - {

    "remove the market value when the answer is changed to no" in {
      val answers = emptyUserAnswers
        .set(ConnectedPersonsPage, true).success.value
        .set(TotalMarketValuePage, BigDecimal(500)).success.value
        .set(ConnectedPersonsPage, false).success.value

      answers.get(TotalMarketValuePage) mustBe None
    }
  }
}
