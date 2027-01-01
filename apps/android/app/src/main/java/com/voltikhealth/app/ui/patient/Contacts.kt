package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.RELATIONS
import com.voltikhealth.app.domain.SavedContact
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.domain.relationName
import com.voltikhealth.app.domain.toSaved
import com.voltikhealth.app.domain.tr
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.FieldError
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.StepNumber
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.LocalEnv
import kotlinx.coroutines.launch

/** Digits only and without the country code of Portugal, to know that two numbers are the same. */
private fun sameNumber(a: String, b: String): Boolean {
    fun key(n: String) = (parsePhone(n) as? Phone.Ok)?.e164 ?: n.filter { it.isDigit() }
    return key(a) == key(b)
}

/**
 * The account's [list] becomes the copy on the phone, for calling someone without internet.
 * Who is only on this phone stays, unless the account has that number already.
 */
fun UserPrefs.withContacts(list: List<EmergencyContact>): UserPrefs =
    copy(contacts = list.map { it.toSaved() } + contacts.filter { c -> c.id == null && list.none { sameNumber(it.phone, c.phone) } })

/** What was asked for and could not be done, in words that help. */
private fun contactFailure(e: Throwable): Int = when {
    e is AppError.Rejected && e.code == "contact_exists" -> R.string.sos_exists
    e is AppError.Rejected && e.code == "contact_limit_reached" -> R.string.sos_limit
    e is AppError.Offline -> R.string.save_offline
    e is AppError.Rejected -> R.string.save_rejected
    else -> R.string.save_server
}

private val PHONE_ONLY = { c: SavedContact -> c.id == null }

/** Tells one contact from the others, also those that only this phone has. */
private fun whichOne(c: EmergencyContact): String = c.id ?: "${c.phone} ${c.name}"

/**
 * "Contactos de emergência": who gets a text when an alert is not answered, in order, and one
 * tap away to call. The list is the account's. A contact that an earlier version kept only on
 * this phone is sent to the account when the person says so, because each one gets a text.
 */
@Composable
fun EmergencyScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    val load = rememberLoad(env.requests.version) { env.repos.circle.emergencyContacts().onSuccess { env.keepContacts(it) } }
    // Calling never waits for the network: until the account answers, the copy of the phone is here.
    val list = load.value ?: env.prefs.contacts.filterNot(PHONE_ONLY).map { it.toContact() }
    val local = if (env.isDemo) emptyList() else env.prefs.contacts.filter(PHONE_ONLY)
    // Which one is open stays when the phone turns: what was typed about one person must never open on another.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<EmergencyContact?>(null) }
    var sending by remember { mutableStateOf(false) }
    fun first(c: EmergencyContact) = env.scope.launch {
        env.repos.circle.orderContacts(listOfNotNull(c.id) + list.mapNotNull { it.id }.filter { it != c.id })
            .onFailure { toaster.show(res.getString(if (it is AppError.Offline) R.string.error_offline_title else R.string.action_failed)) }
        env.changed()
    }
    Page(s(R.string.profile_sos), { env.back() }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(s(R.string.sos_note))
            DexcomNoAlerts()
            if (load.state is Load.Failed) Note(VoltikIcons.Wifioff, s(R.string.sos_offline))
            VList(empty = { if (load.state !is Load.Loading) ListEmpty(s(R.string.sos_empty)) }) {
                list.forEachIndexed { i, c ->
                    row {
                        ContactRow(c, i + 1) {
                            if (load.value != null) {
                                if (i > 0) VButton(s(R.string.sos_up), { first(c) }, variant = BtnVariant.Ghost, small = true)
                                VButton(s(R.string.change), { editing = whichOne(c) }, variant = BtnVariant.Ghost, small = true)
                                VButton(s(R.string.action_remove), { removing = c }, variant = BtnVariant.Ghost, small = true)
                            }
                        }
                    }
                }
            }
            if (load.value != null) VButton(s(R.string.sos_add), { adding = true }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
            if (local.isNotEmpty()) {
                Sect(s(R.string.sos_local), top = 6.dp)
                Body(s(R.string.sos_local_body))
                VList {
                    local.forEach { c ->
                        row {
                            ContactRow(c.toContact(), null) {
                                VButton(s(R.string.change), { editing = whichOne(c.toContact()) }, variant = BtnVariant.Ghost, small = true)
                                VButton(s(R.string.action_remove), { env.updatePrefs { p -> p.copy(contacts = p.contacts - c) } }, variant = BtnVariant.Ghost, small = true)
                            }
                        }
                    }
                }
                VButton(s(R.string.sos_local_save), { sending = true }, variant = BtnVariant.Soft, full = true, enabled = load.value != null)
            }
            Note(VoltikIcons.Info, s(R.string.sos_112))
        }
    }
    if (adding) ContactSheet(null, { adding = false }) { c -> env.repos.circle.addContact(c) }
    (list + local.map { it.toContact() }).firstOrNull { whichOne(it) == editing }?.let { old ->
        key(editing) {
            ContactSheet(old, { editing = null }) { c ->
                // One that was only on the phone goes to the account, and the copy of the phone goes with it.
                if (old.id == null) env.repos.circle.addContact(c).onSuccess { env.updatePrefs { p -> p.copy(contacts = p.contacts.filterNot { it.id == null && it.phone == old.phone && it.name == old.name }) } }
                else env.repos.circle.updateContact(old, c)
            }
        }
    }
    removing?.let { c ->
        // Undoing it would send that person another text: ask first.
        AskDialog(s(R.string.sos_remove_ask, c.name), s(R.string.sos_remove_body), { removing = null }) {
            VButton(s(R.string.sos_remove_yes), {
                removing = null
                env.scope.launch {
                    env.repos.circle.removeContact(c.id.orEmpty()).onSuccess { toaster.show(res.getString(R.string.sos_removed, c.name)) }.onFailure { toaster.show(res.getString(contactFailure(it))) }
                    env.changed()
                }
            }, variant = BtnVariant.Danger, full = true)
            VButton(s(R.string.not_now), { removing = null }, variant = BtnVariant.Soft, full = true)
        }
    }
    if (sending) AskDialog(s(R.string.sos_local_ask), s(R.string.sos_local_ask_body), { sending = false }) {
        VButton(s(R.string.sos_local_save), {
            sending = false
            env.scope.launch { env.sendLocal(local)?.let { toaster.show(res.getString(it.first, it.second)) } ?: toaster.show(res.getString(R.string.changes_saved)); env.changed() }
        }, full = true)
        VButton(s(R.string.not_now), { sending = false }, variant = BtnVariant.Soft, full = true)
    }
}

private fun AppEnv.keepContacts(list: List<EmergencyContact>) {
    if (!isDemo) updatePrefs { it.withContacts(list) }
}

/** Sends each contact to the account, one by one so that the order stays. Stops at the first that does not go, and says which. */
private suspend fun AppEnv.sendLocal(local: List<SavedContact>): Pair<Int, String>? {
    local.forEach { c ->
        val phone = parsePhone(c.phone) as? Phone.Ok ?: return R.string.sos_local_number to c.name
        val error = repos.circle.addContact(EmergencyContact(c.name, c.relation, phone.e164)).exceptionOrNull()
        // The account already has that number: there is nothing left to send.
        if (error != null && (error as? AppError.Rejected)?.code != "contact_exists") return contactFailure(error) to c.name
        updatePrefs { p -> p.copy(contacts = p.contacts - c) }
    }
    return null
}

/** [place]: the order in which they get the text. */
@Composable
private fun ContactRow(c: EmergencyContact, place: Int?, actions: @Composable () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (place != null) StepNumber(place)
            Column(Modifier.weight(1f)) {
                Body(c.name, bold = true)
                Muted(listOf(c.relation, showPhone(c.phone)).filter { it.isNotEmpty() }.joinToString(", "))
                if (place != null && !c.sms) Muted(s(R.string.sos_no_text))
            }
            IconCircle(VoltikIcons.Phone, s(R.string.call_person, firstName(c.name)), { dial(context, c.phone) })
        }
        ChipRow { actions() }
    }
}

/** Adds a contact, or changes [first]. It says when that person is going to get a text. */
@Composable
private fun ContactSheet(first: EmergencyContact?, onDismiss: () -> Unit, onSave: suspend (EmergencyContact) -> Result<EmergencyContact>) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    var name by rememberSaveable { mutableStateOf(first?.name.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(first?.phone?.let(::showPhone).orEmpty()) }
    // Someone who wrote their own words for it keeps them until another is chosen.
    var relation by rememberSaveable { mutableIntStateOf(RELATIONS.indexOfFirst { first != null && tr(it.first, it.second) == relationName(first.relation) }) }
    var sms by rememberSaveable { mutableStateOf(first?.sms ?: true) }
    var wrong by remember { mutableStateOf<FieldProblem?>(null) }
    var failed by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val number = (parsePhone(phone) as? Phone.Ok)?.e164
    // The API writes to a new contact, to a new number and to who starts getting the texts.
    val writes = sms && (first?.id == null || !first.sms || number != first.phone)
    Sheet({ if (!busy) onDismiss() }, if (first == null) s(R.string.sos_add) else s(R.string.sos_edit)) {
        Field(s(R.string.data_name), name, { name = it.take(150) })
        Field(s(R.string.sos_phone), phone, { phone = it.take(24); wrong = null; failed = null }, placeholder = "912 345 678", keyboard = KeyboardType.Phone, error = wrong?.let { problemText(it) })
        Body(s(R.string.sos_relation), Modifier.padding(bottom = 8.dp), bold = true)
        PickChips(RELATIONS.map { tr(it.first, it.second) }, relation.takeIf { it >= 0 }, Modifier.padding(bottom = 14.dp)) { relation = it }
        VList(Modifier.padding(bottom = 10.dp)) { row { Toggle(VoltikIcons.Msg, s(R.string.sos_text), s(R.string.sos_text_sub), sms) { sms = it } } }
        if (writes) Muted(s(R.string.sos_text_notice), Modifier.padding(bottom = 14.dp))
        failed?.let { FieldError(s(it), Modifier.padding(bottom = 14.dp)) }
        VButton(s(R.string.sos_save), save@{
            val checked = when (val p = parsePhone(phone)) { is Phone.Ok -> p.e164; is Phone.Wrong -> { wrong = p.why; return@save } }
            busy = true
            failed = null
            env.scope.launch {
                onSave(EmergencyContact(name.trim(), RELATIONS.getOrNull(relation)?.let { tr(it.first, it.second) } ?: first?.relation.orEmpty(), checked, first?.id, sms))
                    .onSuccess { toaster.show(res.getString(R.string.changes_saved)); env.changed(); onDismiss() }
                    .onFailure { failed = contactFailure(it) }
                busy = false
            }
        }, enabled = name.isNotBlank() && phone.isNotBlank(), loading = busy, full = true)
    }
}
