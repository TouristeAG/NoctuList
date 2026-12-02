package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.runtime.Composable
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.guest_list_pdf_label_companions_many
import com.eventmanager.app.resources.guest_list_pdf_label_companions_one
import com.eventmanager.app.resources.guest_list_pdf_label_max_entries
import com.eventmanager.app.resources.guest_list_pdf_label_nobody_on_list
import com.eventmanager.app.resources.guest_list_pdf_label_on_list
import com.eventmanager.app.resources.guest_list_pdf_label_on_list_breakdown
import com.eventmanager.app.resources.guest_list_pdf_label_plus_ones_inline
import com.eventmanager.app.resources.guest_list_pdf_label_col_name
import com.eventmanager.app.resources.guest_list_pdf_label_col_plus_ones
import com.eventmanager.app.resources.guest_list_pdf_label_col_remarks
import com.eventmanager.app.resources.guest_list_pdf_label_col_type
import com.eventmanager.app.resources.guest_list_pdf_label_col_validity
import com.eventmanager.app.resources.guest_list_pdf_label_entries_left_many
import com.eventmanager.app.resources.guest_list_pdf_label_entries_left_one
import com.eventmanager.app.resources.guest_list_pdf_label_from_day
import com.eventmanager.app.resources.guest_list_pdf_label_generated_on
import com.eventmanager.app.resources.guest_list_pdf_label_guest
import com.eventmanager.app.resources.guest_list_pdf_label_guests
import com.eventmanager.app.resources.guest_list_pdf_label_guests_one
import com.eventmanager.app.resources.guest_list_pdf_label_heading
import com.eventmanager.app.resources.guest_list_pdf_label_list_prefix
import com.eventmanager.app.resources.guest_list_pdf_label_only_day
import com.eventmanager.app.resources.guest_list_pdf_label_people
import com.eventmanager.app.resources.guest_list_pdf_label_people_one
import com.eventmanager.app.resources.guest_list_pdf_label_period_range
import com.eventmanager.app.resources.guest_list_pdf_label_section_external
import com.eventmanager.app.resources.guest_list_pdf_label_section_permanent
import com.eventmanager.app.resources.guest_list_pdf_label_section_temporary
import com.eventmanager.app.resources.guest_list_pdf_label_section_volunteers
import com.eventmanager.app.resources.guest_list_pdf_label_until_day
import com.eventmanager.app.resources.guest_list_pdf_label_legend_volunteer
import com.eventmanager.app.resources.guest_list_pdf_label_legend_temporary
import com.eventmanager.app.resources.guest_list_pdf_label_legend_external
import com.eventmanager.app.resources.guest_list_pdf_label_entries_short
import com.eventmanager.app.resources.guest_list_pdf_label_short_until
import com.eventmanager.app.resources.guest_list_pdf_label_short_from
import com.eventmanager.app.resources.guest_list_pdf_label_volunteer
import com.eventmanager.app.resources.guest_list_pdf_label_volunteers
import com.eventmanager.app.resources.guest_list_pdf_label_volunteers_one
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfLabels
import org.jetbrains.compose.resources.stringResource

/**
 * PDF label templates in the app language, read without arguments so `%s` / `%d` stay for the
 * layout. The English fallback lives in GuestListPdfSetup (GuestListPdfEnglishLabels).
 */
@Composable
fun rememberGuestListPdfLabels(): GuestListPdfLabels = GuestListPdfLabels(
    heading = stringResource(Res.string.guest_list_pdf_label_heading),
    colName = stringResource(Res.string.guest_list_pdf_label_col_name),
    colType = stringResource(Res.string.guest_list_pdf_label_col_type),
    colPlusOnes = stringResource(Res.string.guest_list_pdf_label_col_plus_ones),
    colValidity = stringResource(Res.string.guest_list_pdf_label_col_validity),
    colRemarks = stringResource(Res.string.guest_list_pdf_label_col_remarks),
    volunteer = stringResource(Res.string.guest_list_pdf_label_volunteer),
    guest = stringResource(Res.string.guest_list_pdf_label_guest),
    listPrefix = stringResource(Res.string.guest_list_pdf_label_list_prefix),
    onlyDay = stringResource(Res.string.guest_list_pdf_label_only_day),
    untilDay = stringResource(Res.string.guest_list_pdf_label_until_day),
    fromDay = stringResource(Res.string.guest_list_pdf_label_from_day),
    entriesLeftOne = stringResource(Res.string.guest_list_pdf_label_entries_left_one),
    entriesLeftMany = stringResource(Res.string.guest_list_pdf_label_entries_left_many),
    nobodyOnList = stringResource(Res.string.guest_list_pdf_label_nobody_on_list),
    onList = stringResource(Res.string.guest_list_pdf_label_on_list),
    onListBreakdown = stringResource(Res.string.guest_list_pdf_label_on_list_breakdown),
    people = stringResource(Res.string.guest_list_pdf_label_people),
    peopleOne = stringResource(Res.string.guest_list_pdf_label_people_one),
    companionsOne = stringResource(Res.string.guest_list_pdf_label_companions_one),
    companionsMany = stringResource(Res.string.guest_list_pdf_label_companions_many),
    maxEntries = stringResource(Res.string.guest_list_pdf_label_max_entries),
    plusOnesInline = stringResource(Res.string.guest_list_pdf_label_plus_ones_inline),
    volunteers = stringResource(Res.string.guest_list_pdf_label_volunteers),
    volunteersOne = stringResource(Res.string.guest_list_pdf_label_volunteers_one),
    guests = stringResource(Res.string.guest_list_pdf_label_guests),
    guestsOne = stringResource(Res.string.guest_list_pdf_label_guests_one),
    generatedOn = stringResource(Res.string.guest_list_pdf_label_generated_on),
    periodRange = stringResource(Res.string.guest_list_pdf_label_period_range),
    sectionVolunteers = stringResource(Res.string.guest_list_pdf_label_section_volunteers),
    sectionPermanent = stringResource(Res.string.guest_list_pdf_label_section_permanent),
    sectionTemporary = stringResource(Res.string.guest_list_pdf_label_section_temporary),
    sectionExternal = stringResource(Res.string.guest_list_pdf_label_section_external),
    legendVolunteer = stringResource(Res.string.guest_list_pdf_label_legend_volunteer),
    legendTemporary = stringResource(Res.string.guest_list_pdf_label_legend_temporary),
    legendExternal = stringResource(Res.string.guest_list_pdf_label_legend_external),
    entriesShort = stringResource(Res.string.guest_list_pdf_label_entries_short),
    shortUntil = stringResource(Res.string.guest_list_pdf_label_short_until),
    shortFrom = stringResource(Res.string.guest_list_pdf_label_short_from),
)
