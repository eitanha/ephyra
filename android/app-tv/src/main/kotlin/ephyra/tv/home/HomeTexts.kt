package ephyra.tv.home

import android.content.res.Resources
import ephyra.core.Item
import ephyra.shared.home.RowTitle
import ephyra.tv.R
import ephyra.tv.components.ItemTexts
import ephyra.tv.components.RowTexts
import ephyra.tv.components.progress

/** What the user reads on Home, in their language */
class HomeTexts(private val resources: Resources) {
    private val items = ItemTexts(resources)
    private val rows = RowTexts(resources)

    fun row(title: RowTitle) = rows.title(title)

    /** For screen readers, which cannot see the cards */
    fun card(card: RowCard, withProgress: Boolean): String = when (card) {
        is RowCard.Of -> item(card.item, withProgress)
        RowCard.SeeAll -> items.seeAll
    }

    private fun item(item: Item, withProgress: Boolean): String {
        val name = items.title(item)
        val more = if (withProgress) items.progress(item) else items.facts(item)
        return if (more.isEmpty()) name else resources.getString(R.string.home_card, name, more)
    }

    /** The current row and the card in it, for the same */
    fun selected(row: String, card: RowCard?): String =
        if (card == null) row else resources.getString(R.string.home_card, row, card(card, withProgress = false))
}
