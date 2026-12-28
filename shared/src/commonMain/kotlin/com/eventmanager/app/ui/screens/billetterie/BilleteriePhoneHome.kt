package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * The phone home under the clock: the name search, "Ce soir" (from the entries record), Guest List
 * and Caisse side by side, the counter, tonight's temporary lists and special accesses, then the
 * last entries. The Scanner button stays at the bottom of the screen ([BilleteriePhoneScannerBar]).
 * Sheets orgs have no entries record: they keep the old strip of figures and no last entries.
 */
@Composable
fun BilleteriePhoneHomeBody(
    tonight: BilleterieTonight,
    viewModel: EventManagerViewModel,
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    includeTemporary: Boolean,
    showPos: Boolean,
    showCounter: Boolean,
    onOpenGuestList: () -> Unit,
    onOpenPos: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val zone = GuestListDefaultZoneId
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    val recordOn = viewModel.isEntriesRecordEnabled()
    val entries by viewModel.entriesTonight.collectAsState()
    val tonightEntries = remember(entries, today) { billeterieEntriesOfTonight(entries, today) }
    val enteredIds = remember(tonightEntries) { billeterieEnteredIds(tonightEntries) }
    val figures = remember(guests, tonightEntries, today) { billeterieEntriesFigures(guests, tonightEntries, zone, today) }
    val accessList by viewModel.temporaryGuestVenueAccesses.collectAsState()
    val lists = remember(guests, today, enteredIds) { billeterieTonightLists(guests, zone, today, enteredIds) }
    val accesses = remember(guests, accessList, today, enteredIds) { billeterieTonightAccesses(guests, accessList, zone, today, enteredIds) }
    ProvideAdminMotion(settings) {
        val entrance = rememberAdminEntrance(Unit)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BilleterieHomeSearch(
                volunteers = volunteers,
                guests = guests,
                includeTemporary = includeTemporary,
                onPick = { match ->
                    BilleteriePendingFiche.match = match
                    onOpenGuestList()
                },
                size = HomeSize.Phone,
                modifier = Modifier.adminEntrance(0, entrance = entrance),
            )
            if (recordOn) {
                BilleterieTonightEntriesCard(figures, HomeSize.Phone, Modifier.fillMaxWidth().adminEntrance(1, entrance = entrance))
            }
            Row(
                Modifier.fillMaxWidth().height(150.dp).adminEntrance(2, entrance = entrance),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BilleterieDestinationCard(
                    title = stringResource(Res.string.billeterie_button_guest_list),
                    subtitle = "",
                    icon = billeterieGuestListIcon(),
                    accent = true,
                    onClick = onOpenGuestList,
                    size = HomeSize.Phone,
                    corner = stringResource(Res.string.billetterie_tonight_count, tonight.onList),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                if (showPos) {
                    BilleterieDestinationCard(
                        title = stringResource(Res.string.billetterie_cash_desk),
                        subtitle = "",
                        icon = billeteriePosIcon(),
                        accent = false,
                        onClick = onOpenPos,
                        size = HomeSize.Phone,
                        corner = stringResource(Res.string.billetterie_pos_subtitle),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            if (showCounter) {
                BilleterieCounterCard(viewModel, HomeSize.Phone, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
            }
            if (!recordOn) {
                BilleteriePhoneFigures(tonight, Modifier.adminEntrance(4, entrance = entrance))
            }
            if (includeTemporary) {
                BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.fillMaxWidth().adminEntrance(4, entrance = entrance), bounded = false)
                BilleterieAccessChipsCard(accesses, Modifier.fillMaxWidth().adminEntrance(5, entrance = entrance))
            }
            if (recordOn) {
                BilleterieLastEntriesCard(tonightEntries, HomeSize.Phone, Modifier.fillMaxWidth().adminEntrance(6, entrance = entrance))
            }
        }
    }
}

/** The big Scanner button pinned at the bottom of the phone home. */
@Composable
fun BilleteriePhoneScannerBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .adminPress(interaction, pressedScale = 0.97f)
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.primary)
                .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(30.dp))
            Text(stringResource(Res.string.billeterie_button_scanner), style = MaterialTheme.typography.titleLarge, color = scheme.onPrimary)
        }
    }
}
