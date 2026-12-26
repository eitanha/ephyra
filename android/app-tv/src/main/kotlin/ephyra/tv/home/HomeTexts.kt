package ephyra.tv.home

import android.content.res.Resources
import ephyra.core.Item
import ephyra.shared.features.HomeRowFormatter
import ephyra.shared.features.HomeRowType
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.progress
import ephyra.tv.R

/** What the user reads on Home, in their language */
class HomeTexts(private val resources: Resources) {
    private val items = ItemFormatter(resources)
    private val rows = HomeRowFormatter(resources)

    fun row(title: HomeRowType) = rows.title(title)

    private fun card(card: RowCard, withProgress: Boolean): String = when (card) {
        is RowCard.Of -> item(card.item, withProgress)
        RowCard.SeeAll -> items.seeAll
    }

    private fun item(item: Item, withProgress: Boolean): String {
        val name = items.title(item)
        val more = if (withProgress) items.progress(item) else items.facts(item)
        return if (more.isEmpty()) name else resources.getString(R.string.home_card, name, more)
    }

    /** The current row and the card in it, for screen readers, which cannot see the cards */
    fun selected(row: String, card: RowCard?, withProgress: Boolean): String =
        if (card == null) row else resources.getString(R.string.home_card, row, card(card, withProgress))
}
