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

package uk.gov.hmrc.securitiestransferchargefrontend.pages.sh03.bulk

import play.api.libs.json.JsPath
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.pages.QuestionPage

// The page the user clicked Save and return on (the role page or CYA), so the 'Your file will not be saved' page can send them back to it
case object FileNotSavedReturnPage extends QuestionPage[Call] {

  override def path: JsPath = JsPath \ toString

  override def toString: String = "fileNotSavedReturnPage"
}
