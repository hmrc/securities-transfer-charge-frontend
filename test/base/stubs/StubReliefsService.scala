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

package base.stubs

import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.securitiestransferchargefrontend.models.Relief
import uk.gov.hmrc.securitiestransferchargefrontend.services.ReliefsService
import uk.gov.hmrc.securitiestransferchargefrontend.services.fileupload.ReliefNames

import scala.concurrent.Future

/** Supplies a fixed list of reliefs, so tests don't need Mongo or the submissions service. */
class StubReliefsService(reliefs: Seq[Relief] = StubReliefsService.reliefs) extends ReliefsService {
  override def getReliefs()(implicit hc: HeaderCarrier): Future[Seq[Relief]] = Future.successful(reliefs)
}

object StubReliefsService {
  // The reliefs the frontend used before they came from the submissions service.
  val reliefs: Seq[Relief] = Seq(
    "Group Relief",
    "Maintenance Funds for Historic Buildings exemption",
    "Transfers to Charities etc exemption",
    "Stock loans and repos exemption",
    "Intermediaries Relief",
    "Resolution of Financial Institutions Exemption",
    "Recognised Growth Markets Exemption",
    "Hybrid Capital Instruments exemption",
    "New UK Listings Exemption",
    "Demergers Exemption",
    "Insertion of new holding company exemption",
    "Stock loans and repos: return prevented by insolvency exemption",
    "PISCES exemption",
    "Qualifying Asset Holding Companies Relief"
  ).map(Relief(_, 100))

  // In the form the upload validator expects: see ReliefNames.from.
  val names: ReliefNames = ReliefNames.from(reliefs)
}
