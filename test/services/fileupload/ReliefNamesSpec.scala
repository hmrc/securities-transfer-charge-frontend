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

package services.fileupload

import base.SpecBase
import uk.gov.hmrc.securitiestransferchargefrontend.models.Relief
import uk.gov.hmrc.securitiestransferchargefrontend.services.fileupload.ReliefNames

class ReliefNamesSpec extends SpecBase {

  private val reliefNames = ReliefNames.from(Seq(Relief("Charities Relief", 100), Relief("PISCES", 100)))

  "ReliefNames.isAllowed" - {

    "must allow a name in the list" in {
      reliefNames.isAllowed("Charities Relief") mustBe true
    }

    "must ignore case and surrounding spaces" in {
      reliefNames.isAllowed("  charities RELIEF ") mustBe true
      reliefNames.isAllowed("pisces") mustBe true
    }

    "must reject a name not in the list" in {
      reliefNames.isAllowed("Made Up Relief") mustBe false
    }

    "must reject everything when there are no reliefs" in {
      ReliefNames.from(Seq.empty).isAllowed("Charities Relief") mustBe false
    }
  }

  "ReliefNames.officialName" - {

    "must give the name as it appears in the list when the case or spaces differ" in {
      reliefNames.officialName("  charities RELIEF ") mustBe Some("Charities Relief")
      reliefNames.officialName("pisces") mustBe Some("PISCES")
    }

    "must give the same name back when it already matches exactly" in {
      reliefNames.officialName("Charities Relief") mustBe Some("Charities Relief")
    }

    "must give nothing for a name not in the list" in {
      reliefNames.officialName("Made Up Relief") mustBe None
    }
  }
}
