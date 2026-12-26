package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.Details
import ephyra.core.MediaVersion
import ephyra.mobile.components.SectionTitle
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.shared.R as Shared
import ephyra.shared.features.details.AboutFormatter
import ephyra.shared.features.details.Fact
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** The rest of what the server knows */
@Composable
fun AboutSection(details: Details, version: MediaVersion?) {
    val resources = LocalResources.current
    val facts = remember(details, version, resources) { AboutFormatter(resources).facts(details, version) }
    val columns = if (isWide()) 4 else 2

    Column(Modifier.fillMaxWidth().padding(sideEdges()), Arrangement.spacedBy(20.dp)) {
        SectionTitle(stringResource(Shared.string.details_about))
        for (line in facts.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(if (isWide()) 48.dp else 16.dp)) {
            for (fact in line) FactText(fact, Modifier.weight(1f))
            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun FactText(fact: Fact, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    Label(fact.name, TextStyles.FactName, Colors.Detail, maxLines = 1)
    Label(fact.value, TextStyles.Fact, Colors.CardDetail)
}
