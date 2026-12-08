package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.stats.ShopSource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Toll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.cloud.DeleteState
import dev.vishnuv.realitycheck.ui.OurAiViewModel
import dev.vishnuv.realitycheck.ui.components.RcChevron
import dev.vishnuv.realitycheck.ui.components.RcConfirmDialog
import dev.vishnuv.realitycheck.ui.components.LocalProblemPill
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.shop.ShopSheet
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// Settings' "Account and credits" group: sign in, credits and Buy credits, sign out, delete account. The
// mockup is `settings` in options/c.js.

/** The group wired to the account, the shop sheet and the confirm dialogs. */
@Composable
fun AccountSection(
    model: OurAiViewModel = hiltViewModel(),
    deleting: DeleteAccountViewModel = hiltViewModel(),
) {
    val user by model.user.collectAsStateWithLifecycle()
    val credits by model.credits.collectAsStateWithLifecycle()
    val deleteState by deleting.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pill = LocalProblemPill.current
    var buyOpen by rememberSaveable { mutableStateOf(false) }
    var signOutOpen by rememberSaveable { mutableStateOf(false) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }

    val signedIn = user
    LaunchedEffect(signedIn?.uid) { if (signedIn != null) model.refresh() }
    // A failed sign-in says so at the bottom, with Try again; closing the account picker says nothing
    LaunchedEffect(model) {
        model.signInFailed.collect {
            pill.show(str(R.string.account_couldnt_sign_in), str(R.string.problem_try_again)) { model.signIn(context) }
        }
    }
    // The deletion signs the account out before it reports Done, so the dialog is closed by the state, not by the
    // account: it stays through Working and is dropped once it is finished
    LaunchedEffect(deleteState) {
        if (deleteState == DeleteState.Done) {
            deleteOpen = false
            deleting.reset()
        }
    }

    AccountGroup(
        state = accountState(model.signInReady, signedIn != null, signedIn?.email, credits),
        onSignIn = { model.signIn(context) },
        onSignOut = { signOutOpen = true },
        onBuy = { buyOpen = true },
        onDelete = { deleteOpen = true },
    )

    if (buyOpen) {
        ShopSheet(need = null, have = credits, source = ShopSource.SETTINGS, routes = emptyList(), onRoute = {}, onDismiss = { buyOpen = false })
    }
    if (signOutOpen) {
        RcConfirmDialog(
            title = stringResource(R.string.account_section_sign_out),
            text = stringResource(R.string.account_section_your_credits_stay_with_your),
            keepText = stringResource(R.string.account_section_stay_signed_in),
            goText = stringResource(R.string.account_section_sign_out_2),
            onKeep = { signOutOpen = false },
            onGo = {
                signOutOpen = false
                model.signOut()
            },
            danger = false,
        )
    }
    if (deleteOpen) {
        DeleteAccountDialog(
            credits = credits,
            state = deleteState,
            onDelete = deleting::delete,
            onKeep = {
                deleteOpen = false
                deleting.reset()
            },
        )
    }
    // The shop's messages are shown by the activity's pill, on any screen
}

/** The group for one [AccountState]. Stateless: the caller decides what each tap does. */
@Composable
fun AccountGroup(
    state: AccountState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onBuy: () -> Unit,
    onDelete: () -> Unit = {},
) {
    SettingsGroup {
        when (state) {
            AccountState.Unavailable -> GroupRow(
                title = stringResource(R.string.account_section_our_ai_isn_t_in),
                subtitle = stringResource(R.string.account_section_making_a_scene_with_your),
                leading = { AccountIcon(Icons.Outlined.Info) },
            )
            AccountState.SignedOut -> GroupRow(
                title = stringResource(R.string.join_steps_sign_in_with_google),
                subtitle = stringResource(R.string.account_section_to_make_scenes_with_our),
                leading = { AccountIcon(Icons.Outlined.Person) },
                trailing = { RcChevron() },
                onClick = onSignIn,
            )
            is AccountState.SignedIn -> {
                GroupRow(
                    title = stringResource(R.string.account_section_signed_in_with_google),
                    subtitle = state.email,
                    subtitleLines = 1,
                    leading = { Avatar(avatarLetter(state.email)) },
                    trailing = { RcChevron() },
                    label = listOfNotNull(stringResource(R.string.account_section_signed_in_with_google), state.email, stringResource(R.string.account_section_sign_out_2)).joinToString(". "),
                    onClick = onSignOut,
                )
                GroupRow(
                    title = creditsLabel(state.credits),
                    subtitle = stringResource(R.string.account_section_spent_on_our_ai_scenes),
                    tabularTitle = true,
                    leading = { AccountIcon(Icons.Outlined.Toll) },
                    trailing = { PillButton(stringResource(R.string.account_section_buy_credits), ink = true, onClick = onBuy) },
                )
                // The title stays plain: red is kept for the dialog's button
                GroupRow(
                    title = stringResource(R.string.account_section_delete_account),
                    subtitle = stringResource(R.string.account_section_credits_and_the_server_s),
                    leading = { AccountIcon(Icons.Outlined.DeleteOutline) },
                    trailing = { RcChevron() },
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun AccountIcon(icon: ImageVector) = RowCircle {
    Icon(icon, contentDescription = null, tint = RcTheme.colors.textPrimary, modifier = Modifier.size(20.dp))
}

// 40 dp, the letter of the email; the person icon when there's none. On the card it is white in light, raised in dark.
@Composable
private fun Avatar(letter: String?) {
    val c = RcTheme.colors
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (c.isDark) c.cardRaised else c.background),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) {
            Text(
                letter,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
                color = c.textPrimary,
            )
        } else {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

// ---- Previews: every state, light and dark ----

@Composable
private fun PreviewGroup(dark: Boolean, state: AccountState) {
    DoomPetTheme(darkTheme = dark) {
        Box(Modifier.background(RcTheme.colors.background).padding(16.dp)) {
            AccountGroup(state, onSignIn = {}, onSignOut = {}, onBuy = {}, onDelete = {})
        }
    }
}

@Preview(name = "Unavailable, light", widthDp = 360)
@Composable
private fun UnavailableLight() = PreviewGroup(false, AccountState.Unavailable)

@Preview(name = "Unavailable, dark", widthDp = 360)
@Composable
private fun UnavailableDark() = PreviewGroup(true, AccountState.Unavailable)

@Preview(name = "Signed out, light", widthDp = 360)
@Composable
private fun SignedOutLight() = PreviewGroup(false, AccountState.SignedOut)

@Preview(name = "Signed out, dark", widthDp = 360)
@Composable
private fun SignedOutDark() = PreviewGroup(true, AccountState.SignedOut)

@Preview(name = "Signed in, light", widthDp = 360)
@Composable
private fun SignedInLight() = PreviewGroup(false, AccountState.SignedIn("asha.k@example.com", 9))

@Preview(name = "Signed in, dark", widthDp = 360)
@Composable
private fun SignedInDark() = PreviewGroup(true, AccountState.SignedIn("asha.k@example.com", 9))

@Preview(name = "Signed in, credits loading, no email, light", widthDp = 360)
@Composable
private fun LoadingLight() = PreviewGroup(false, AccountState.SignedIn(null, null))

@Preview(name = "Signed in, long email, dark", widthDp = 360)
@Composable
private fun LongEmailDark() = PreviewGroup(true, AccountState.SignedIn("a.very.long.address.for.a.test@some-long-domain-name.example.com", 1))
