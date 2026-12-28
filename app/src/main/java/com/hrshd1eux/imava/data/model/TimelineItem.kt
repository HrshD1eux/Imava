package com.hrshd1eux.imava.data.model

import androidx.compose.runtime.Immutable

@Immutable
sealed interface TimelineItem {
    @Immutable
    data class Header(val title: String) : TimelineItem
    @Immutable
    data class Media(val item: MediaItem) : TimelineItem
}
