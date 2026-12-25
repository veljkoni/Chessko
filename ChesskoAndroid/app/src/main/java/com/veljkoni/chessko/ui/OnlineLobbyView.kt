package com.veljkoni.chessko.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.online.ClockSpec
import com.veljkoni.chessko.online.OnlineCode
import com.veljkoni.chessko.online.OnlineNotice
import com.veljkoni.chessko.online.OnlineState
import com.veljkoni.chessko.online.OnlineViewModel
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.dsSecondaryButtonColors

// Lobi igre preko interneta (Android strana iOS `OnlineLobbyView`). Crta se unutar
// `OnlineGameView` dok partije nema (Idle, Connecting, Lobby, Inviting, Invited).
// Sve odluke donosi `OnlineViewModel`; ovde se samo crta i prosledjuju radnje.
// `Idle` dok je ekran otvoren znaci „povezujem".

/** Iz serverskog obavestenja u tekst (isti ključevi kao iOS `OnlineNoticeText`). */
fun onlineNoticeText(notice: OnlineNotice): String = when (notice) {
    OnlineNotice.OFFLINE -> loc("Prijatelj trenutno nije dostupan. Neka otvori „Igraj preko interneta“.")
    OnlineNotice.BUSY -> loc("Prijatelj je već u partiji.")
    OnlineNotice.SELF_CODE -> loc("To je tvoj kod.")
    OnlineNotice.RATE_LIMITED -> loc("Previše poziva, pokušaj za minut.")
    OnlineNotice.BAD_CODE -> loc("Neispravan kod.")
    OnlineNotice.DECLINED -> loc("Prijatelj je odbio poziv.")
    OnlineNotice.INVITE_CANCELLED -> loc("Poziv je otkazan.")
    OnlineNotice.DRAW_DECLINED -> loc("Prijatelj je odbio remi.")
    // Masina ga ne emituje (tiho se resava); grana postoji da `when` bude iscrpan.
    OnlineNotice.CODE_TAKEN -> ""
    OnlineNotice.NEEDS_UPDATE -> loc("Prijatelj treba da ažurira aplikaciju za igru na vreme.")
}

/** Velika slova, samo znaci azbuke koda, najvise 6, crtica posle treceg. */
fun formatOnlineCodeInput(input: String): String {
    val raw = input.uppercase().filter { OnlineCode.ALPHABET.contains(it) }.take(OnlineCode.LENGTH)
    return if (raw.length > 3) raw.take(3) + "-" + raw.drop(3) else raw
}

// Kod je najveci tekst na ekranu (serif, uvek latinica), kod prijatelja manji.
private val MyCodeSize = 60.sp
private val MyCodeMinSize = 24.sp
private val FriendCodeSize = 25.sp

/** Ivica polja i podloga izbora vremena (slika „Igra preko interneta"). */
private val FieldShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnlineLobbyView(vm: OnlineViewModel, modifier: Modifier = Modifier) {
    val state = vm.state
    val isConnected = state is OnlineState.Lobby || state is OnlineState.Inviting || state is OnlineState.Invited
    val isInviting = state is OnlineState.Inviting
    val invitedFrom = (state as? OnlineState.Invited)?.from
    val invitedClock = (state as? OnlineState.Invited)?.clock
    var friendInput by remember { mutableStateOf(TextFieldValue("")) }
    val feedback = remember { BringIntoViewRequester() }
    val notice = vm.notice?.takeIf { it != OnlineNotice.CODE_TAKEN }
    LaunchedEffect(notice) { if (notice != null) feedback.bringIntoView() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = DS.Space.l),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            MyCodeSection(vm)
            DSRowDivider()
            Spacer(modifier = Modifier.height(20.dp))
            InviteSection(
                vm = vm,
                isConnected = isConnected,
                isInviting = isInviting,
                input = friendInput,
                onInputChange = { friendInput = it }
            )
            Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(feedback)) {
                if (vm.updateRequired) {
                    Text(
                        text = loc("Za igru preko interneta potrebna je novija verzija aplikacije."),
                        color = DS.inkMuted,
                        style = Type.body,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.l).testTag("online.updateRequired")
                    )
                } else if (!isConnected) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.l),
                        horizontalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = DS.inkMuted)
                        Text(text = loc("Povezujem…"), color = DS.inkMuted, style = Type.body)
                    }
                }
                if (notice != null) {
                    Text(
                        text = onlineNoticeText(notice),
                        color = DS.ink,
                        style = Type.body,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = DS.Space.l)
                            .background(DS.fill, RoundedCornerShape(DS.Radius.m))
                            .padding(DS.Space.m)
                            .testTag("online.notice")
                    )
                }
            }
        }
    }

    if (invitedFrom != null) {
        // Bez `onDismissRequest`: poziv se zatvara samo izborom (kao iOS alert).
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    text = loc("Kod %@ te poziva na partiju").replace("%@", OnlineCode.format(invitedFrom)),
                    color = DS.ink,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = loc("Partija: %@").replace(
                        "%@", invitedClock?.let { OnlineViewModel.clockLabel(it) } ?: loc("Bez sata")
                    ),
                    color = DS.inkMuted,
                    style = Type.body,
                    modifier = Modifier.testTag("online.invitedClock")
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.accept() }) {
                    Text(text = loc("Prihvati"), color = DS.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.decline() }) {
                    Text(text = loc("Odbij"), color = DS.accent)
                }
            },
            containerColor = DS.surface,
            shape = DialogShape
        )
    }
}

@Composable
private fun MyCodeSection(vm: OnlineViewModel) {
    val context = LocalContext.current
    val formatted = OnlineCode.format(vm.myCode)
    // Citac ekrana cita kod slovo po slovo.
    val spelled = formatted.toList().joinToString(" ")
    val copy: @Composable (Modifier) -> Unit = { m ->
        PuzzleButton(
            icon = "kopiraj",
            label = loc("Kopiraj"),
            onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Chessko", formatted))
            },
            modifier = m
        )
    }
    val share: @Composable (Modifier) -> Unit = { m ->
        PuzzleButton(
            icon = "podeli",
            label = loc("Podeli kod"),
            onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, formatted)
                }
                context.startActivity(Intent.createChooser(send, loc("Podeli kod")))
            },
            modifier = m
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = loc("Tvoj kod"), color = DS.inkMuted, style = Type.body)
        // Jedan red: smanjuje se umesto da se lomi.
        BasicText(
            text = formatted,
            style = Type.latinSerif(MyCodeSize).copy(color = DS.ink),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = MyCodeMinSize, maxFontSize = MyCodeSize),
            modifier = Modifier
                .padding(top = DS.Space.xs)
                .testTag("online.myCode")
                .semantics { contentDescription = spelled }
        )
        Spacer(modifier = Modifier.height(18.dp))
        // Uz veliki tekst jedno ispod drugog, da natpisi ostanu celi.
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                copy(Modifier.fillMaxWidth())
                share(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            ) {
                copy(Modifier.weight(1f).fillMaxHeight())
                share(Modifier.weight(1f).fillMaxHeight())
            }
        }
        TextButton(
            onClick = { vm.newCode() },
            shape = ButtonShape,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .heightIn(min = 48.dp)
                .padding(vertical = DS.Space.xs)
        ) {
            Text(text = loc("Novi kod"), color = DS.accent, style = Type.body, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(DS.Space.s))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InviteSection(
    vm: OnlineViewModel,
    isConnected: Boolean,
    isInviting: Boolean,
    input: TextFieldValue,
    onInputChange: (TextFieldValue) -> Unit
) {
    val invite = { if (isConnected) vm.invite(input.text) }
    // Tastatura ne sme da pokrije polje ni „Pozovi": kad se otvori, ceo blok se dovede iznad nje.
    val form = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, imeBottom) { if (focused && imeBottom > 0) form.bringIntoView() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = loc("Pozovi prijatelja"),
            color = DS.ink,
            style = Type.title,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(DS.Space.m))
        if (isInviting) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = DS.accent)
                Text(text = loc("Čekam da prijatelj prihvati…"), color = DS.ink, style = Type.body)
            }
            Spacer(modifier = Modifier.height(DS.Space.m))
            Button(
                onClick = { vm.cancelInvite() },
                shape = ButtonShape,
                colors = dsSecondaryButtonColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(text = loc("Otkaži"), style = Type.body, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(form)) {
                val fieldLabel = loc("Kod prijatelja")
                Text(
                    text = fieldLabel,
                    color = DS.inkMuted,
                    style = Type.body,
                    modifier = Modifier.clearAndSetSemantics { }
                )
                Spacer(modifier = Modifier.height(DS.Space.s))
                val codeStyle = Type.latinSerif(FriendCodeSize)
                BasicTextField(
                    value = input,
                    onValueChange = { v ->
                        val formatted = formatOnlineCodeInput(v.text)
                        onInputChange(TextFieldValue(formatted, TextRange(formatted.length)))
                    },
                    singleLine = true,
                    textStyle = codeStyle.copy(color = DS.ink),
                    cursorBrush = SolidColor(DS.accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { invite() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = fieldLabel }
                        .testTag("online.friendCode"),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .border(1.5.dp, DS.inkMuted, FieldShape)
                                .padding(horizontal = DS.Space.l),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (input.text.isEmpty()) {
                                Text(
                                    text = "K7M-4QX",
                                    color = DS.inkMuted.copy(alpha = 0.6f),
                                    style = codeStyle,
                                    modifier = Modifier.clearAndSetSemantics { }
                                )
                            }
                            inner()
                        }
                    }
                )
                Spacer(modifier = Modifier.height(18.dp))
                ClockPicker(vm)
                Spacer(modifier = Modifier.height(22.dp))
                val enabled = isConnected && input.text.isNotEmpty()
                Button(
                    onClick = { invite() },
                    enabled = enabled,
                    shape = ButtonShape,
                    // Nedostupno: ista boja, 38 % providnosti (kao iOS).
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DS.accent, contentColor = DS.onAccent,
                        disabledContainerColor = DS.accent, disabledContentColor = DS.onAccent
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).alpha(if (enabled) 1f else 0.38f)
                ) {
                    Text(text = loc("Pozovi"), style = Type.heading)
                }
            }
        }
    }
}

/** Izbor vremena za poziv: `3+2` / `10+5` / Bez sata. Pamti se kroz `OnlineViewModel`. */
@Composable
private fun ClockPicker(vm: OnlineViewModel) {
    val options: List<Pair<ClockSpec?, String>> = listOf(
        ClockSpec.BLITZ to OnlineViewModel.clockLabel(ClockSpec.BLITZ),
        ClockSpec.RAPID to OnlineViewModel.clockLabel(ClockSpec.RAPID),
        null to loc("Bez sata"),
    )
    val option: @Composable (ClockSpec?, String, Modifier) -> Unit = { spec, label, m ->
        val selected = vm.selectedClock == spec
        Box(
            modifier = m
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) DS.accent else Color.Transparent)
                .selectable(selected = selected, role = Role.RadioButton, onClick = { vm.selectClock(spec) })
                .padding(horizontal = DS.Space.xs),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) DS.onAccent else DS.ink,
                style = Type.body.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s), modifier = Modifier.fillMaxWidth()) {
        Text(text = loc("Vreme"), color = DS.inkMuted, style = Type.body)
        val picker = Modifier
            .fillMaxWidth()
            .clip(FieldShape)
            .background(DS.surface)
            .padding(DS.Space.xs)
            .testTag("online.clockPicker")
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(modifier = picker, verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
                for ((spec, label) in options) option(spec, label, Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = picker.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)
            ) {
                for ((spec, label) in options) option(spec, label, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}
