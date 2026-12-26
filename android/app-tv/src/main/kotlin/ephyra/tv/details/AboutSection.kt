package ephyra.tv.details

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
import ephyra.shared.R as Shared
import ephyra.shared.features.details.AboutFormatter
import ephyra.shared.features.details.Fact
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.SectionTitle
import ephyra.tv.ui.TextStyles

private const val COLUMNS = 4

/** The rest of what the server knows. The remote cannot go into it, so it shows under the section before */
@Composable
fun AboutSection(details: Details, version: MediaVersion?) {
    val resources = LocalResources.current
    val facts = remember(details, version, resources) { AboutFormatter(resources).facts(details, version) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 48.dp), Arrangement.spacedBy(14.dp)) {
        SectionTitle(stringResource(Shared.string.details_about))
        for (line in facts.chunked(COLUMNS)) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            for (fact in line) FactText(fact, Modifier.weight(1f))
            repeat(COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun FactText(fact: Fact, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(3.dp)) {
    Label(fact.name, TextStyles.FactName, Colors.Detail, maxLines = 1)
    Label(fact.value, TextStyles.Fact, Colors.CardDetail, maxLines = 2)
}
