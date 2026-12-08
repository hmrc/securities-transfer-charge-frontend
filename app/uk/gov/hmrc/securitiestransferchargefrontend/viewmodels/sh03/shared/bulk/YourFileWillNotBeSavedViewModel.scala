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

package uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.sh03.shared.bulk

import play.api.i18n.Messages
import play.api.mvc.Call
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion
import uk.gov.hmrc.securitiestransferchargefrontend.viewmodels.dashboard.DraftDeletion.{InDays, Today, Tomorrow, formatTime}

final case class YourFileWillNotBeSavedViewModel(deletion: DraftDeletion, continueCall: Call) {

  def draftAvailability(implicit messages: Messages): String = deletion match {
    case InDays(days)   => messages("yourFileWillNotBeSaved.availableFor", days)
    case Tomorrow(at)   => messages("yourFileWillNotBeSaved.availableUntilTomorrow", formatTime(at))
    case Today(at)      => messages("yourFileWillNotBeSaved.availableUntilToday", formatTime(at))
  }
}
