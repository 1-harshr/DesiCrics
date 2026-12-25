package com.harsh.desicrics.ui.signin
import com.harsh.desicrics.designsystem.component.ErrorBanner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.harsh.desicrics.auth.SignInConfig
import com.harsh.desicrics.auth.SignInError
import com.harsh.desicrics.auth.SocialProvider
import com.harsh.desicrics.auth.rememberPhoneVerifier
import com.harsh.desicrics.auth.rememberSocialSignIn
import com.harsh.desicrics.designsystem.component.BrandHeader
import com.harsh.desicrics.designsystem.component.BrandStatusBar
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.OtpField
import com.harsh.desicrics.designsystem.component.PasswordField
import com.harsh.desicrics.designsystem.component.PhoneNumberField
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.TonalButton
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.icon.DesiIllustrations
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.app_name
import com.harsh.desicrics.resources.common_phone_country
import com.harsh.desicrics.resources.common_phone_placeholder
import com.harsh.desicrics.resources.common_phone_prefix
import com.harsh.desicrics.resources.signin_change_number
import com.harsh.desicrics.resources.signin_continue_with_email
import com.harsh.desicrics.resources.signin_email_create_hint
import com.harsh.desicrics.resources.signin_email_have_account
import com.harsh.desicrics.resources.signin_email_hint
import com.harsh.desicrics.resources.signin_email_new_here
import com.harsh.desicrics.resources.signin_email_create_submit
import com.harsh.desicrics.resources.signin_email_create_title
import com.harsh.desicrics.resources.signin_email_label
import com.harsh.desicrics.resources.signin_email_placeholder
import com.harsh.desicrics.resources.signin_email_submit
import com.harsh.desicrics.resources.signin_email_title
import com.harsh.desicrics.resources.signin_forgot_password
import com.harsh.desicrics.resources.signin_reset_sent
import com.harsh.desicrics.resources.signin_password_hide
import com.harsh.desicrics.resources.signin_password_hint
import com.harsh.desicrics.resources.signin_password_label
import com.harsh.desicrics.resources.signin_password_show
import com.harsh.desicrics.resources.signin_code_hint
import com.harsh.desicrics.resources.signin_code_sent
import com.harsh.desicrics.resources.signin_code_title
import com.harsh.desicrics.resources.signin_continue_with
import com.harsh.desicrics.resources.signin_hero_subtitle
import com.harsh.desicrics.resources.signin_hero_title
import com.harsh.desicrics.resources.signin_link_hint
import com.harsh.desicrics.resources.signin_link_join_code
import com.harsh.desicrics.resources.signin_link_join_team
import com.harsh.desicrics.resources.signin_link_match
import com.harsh.desicrics.resources.signin_link_match_teams
import com.harsh.desicrics.resources.signin_link_tournament
import com.harsh.desicrics.resources.signin_link_tournament_named
import com.harsh.desicrics.resources.signin_other_ways
import com.harsh.desicrics.resources.signin_phone_hint
import com.harsh.desicrics.resources.signin_phone_label
import com.harsh.desicrics.resources.signin_phone_title
import com.harsh.desicrics.resources.signin_resend_code
import com.harsh.desicrics.resources.signin_send_code
import com.harsh.desicrics.resources.signin_social_hint
import com.harsh.desicrics.resources.signin_social_title
import com.harsh.desicrics.resources.signin_verify
import com.harsh.desicrics.ui.safety.LegalNote
import com.harsh.desicrics.ui.system.LightStatusBarIcons
import com.harsh.desicrics.ui.text.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Which form the sign-in card shows: the first choice, the code texted to a number, or email and password. */
private enum class Mode { START, CODE, EMAIL }

/** Everything the sign-in screen can ask for, so previews and tests can pass only what they need. */
class SignInActions(
    val onSendCode: (phoneNumber: String) -> Unit = {},
    val onVerifyCode: (code: String) -> Unit = {},
    val onChangeNumber: () -> Unit = {},
    val onSocialSignIn: (SocialProvider) -> Unit = {},
    val onOpenEmail: () -> Unit = {},
    val onEmailModeChange: (EmailMode) -> Unit = {},
    val onEmailChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onSubmitEmail: () -> Unit = {},
    val onCloseEmail: () -> Unit = {},
    val onForgotPassword: () -> Unit = {},
)

/** The card's rounded top, drawn over the green so the two read as one sheet. */
private val CardShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private const val PHONE_DIGITS = 10

/** [link] is the path of a link the app was opened with, kept until sign-in; the screen says what it's for (#254). */
@Composable
fun SignInScreen(link: String? = null, viewModel: SignInViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(link) { viewModel.showLink(link) }
    val socialSignIn = rememberSocialSignIn()
    val verifier = rememberPhoneVerifier()

    LightStatusBarIcons()
    // Back from the code or email form returns to the first choice rather than leaving the app.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.emailMode != null || state.phoneStep is PhoneStep.EnterCode,
        onBackCompleted = { if (state.emailMode != null) viewModel.closeEmail() else viewModel.changePhoneNumber() },
    )
    SignInContent(
        state = state,
        providers = socialSignIn.providers,
        // Phone sign-in is off for this release; only a build that turns it on (signin.phone) shows it.
        phoneEnabled = SignInConfig.PHONE,
        actions = SignInActions(
            onSendCode = { viewModel.sendPhoneCode(it, verifier) },
            onVerifyCode = viewModel::verifyPhoneCode,
            onChangeNumber = viewModel::changePhoneNumber,
            onSocialSignIn = { viewModel.signIn(it, socialSignIn) },
            onOpenEmail = viewModel::openEmail,
            onEmailModeChange = viewModel::setEmailMode,
            onEmailChange = viewModel::updateEmail,
            onPasswordChange = viewModel::updatePassword,
            onSubmitEmail = viewModel::submitEmail,
            onCloseEmail = viewModel::closeEmail,
            onForgotPassword = viewModel::sendPasswordReset,
        ),
    )
}

/** The sign-in screen without its ViewModel, so previews and tests can render any state. */
@Composable
fun SignInContent(
    state: SignInUiState,
    providers: List<SocialProvider>,
    phoneEnabled: Boolean,
    actions: SignInActions,
) {
    val mode = when {
        state.emailMode != null -> Mode.EMAIL
        state.phoneStep is PhoneStep.EnterCode -> Mode.CODE
        else -> Mode.START
    }
    val quick = DesiTheme.motion.QUICK_MS
    val base = DesiTheme.motion.BASE_MS

    // Email is a step of its own, like a pushed screen; the first choice and the code share the hero.
    AnimatedContent(
        targetState = mode == Mode.EMAIL,
        transitionSpec = { fadeIn(tween(base)) togetherWith fadeOut(tween(quick)) },
        label = "sign-in step",
    ) { email ->
        if (email) EmailStep(state, actions)
        else HeroAndCard(mode, state, providers, phoneEnabled, actions)
    }
}

/**
 * The hero takes whatever height the card doesn't need, so the card sits at the bottom with no blank band
 * under it; when the screen is short (landscape, or the keyboard is up) the hero scrolls instead (#69).
 */
@Composable
private fun HeroAndCard(mode: Mode, state: SignInUiState, providers: List<SocialProvider>, phoneEnabled: Boolean, actions: SignInActions) {
    val colors = DesiTheme.colors
    val quick = DesiTheme.motion.QUICK_MS
    val base = DesiTheme.motion.BASE_MS
    Column(Modifier.fillMaxSize().background(colors.brandStrong).imePadding()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            Column(Modifier.verticalScroll(rememberScrollState())) { Hero(minHeight = room) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(colors.surface)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = DesiTheme.space.s6, vertical = DesiTheme.space.s8),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = { fadeIn(tween(base)) togetherWith fadeOut(tween(quick)) },
                label = "sign-in form",
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            ) { current ->
                Column(verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s4)) {
                    // Each form shows Feedback(state) right under its main button, where the eye already is.
                    when (current) {
                        Mode.CODE -> CodeForm(state, actions.onVerifyCode, actions.onChangeNumber, onResend = actions.onSendCode)
                        else ->
                            if (phoneEnabled) PhoneForm(state, providers, actions)
                            else SocialForm(state, providers, actions)
                    }
                }
            }
        }
    }
}

/**
 * Full-bleed green header. The app icon's ball is the hero: drawn large on the right, bleeding off the
 * edge above the crease, and delivered in from the left on first show. Name, headline and pitch below.
 */
@Composable
private fun Hero(minHeight: Dp) {
    val colors = DesiTheme.colors
    val crease = colors.onBrandStrong.copy(alpha = 0.28f)
    val stripe = colors.onBrandStrong.copy(alpha = 0.045f)

    // The delivery: slides in from the left and settles. It waits a beat so the splash has cleared before
    // the ball moves. System "remove animations" makes this instant, and previews show it already settled.
    val inPreview = LocalInspectionMode.current
    val travel = remember { Animatable(if (inPreview) 1f else 0f) }
    LaunchedEffect(Unit) {
        travel.animateTo(1f, tween(durationMillis = 1400, delayMillis = 300, easing = DesiTheme.motion.emphasizedDecelerate))
    }

    Box(
        Modifier
            .fillMaxWidth()
            .background(colors.brandStrong)
            .drawBehind {
                // A lighter pitch strip under the ball, as on the app icon.
                val stripWidth = size.width * 0.42f
                drawRect(stripe, topLeft = Offset(size.width - stripWidth, 0f), size = Size(stripWidth, size.height))
            },
    ) {
        // Art at the top, words at the bottom just above the card, however tall the hero ends up.
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = DesiTheme.space.s4, bottom = DesiTheme.space.s8),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
            Text(
                stringResource(Res.string.app_name).uppercase(),
                style = DesiTheme.type.label,
                color = colors.onBrandStrong.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = DesiTheme.space.s6),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(HeroArtHeight)
                    .drawBehind {
                        // The popping crease the ball is about to cross.
                        drawRoundRect(
                            crease,
                            topLeft = Offset(size.width * 0.35f, size.height - 6.dp.toPx()),
                            size = Size(size.width * 0.65f, 2.dp.toPx()),
                            cornerRadius = CornerRadius(1.dp.toPx()),
                        )
                    },
            ) {
                Image(
                    painterResource(DesiIllustrations.BallHero),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .requiredWidth(HeroArtWidth)
                        .aspectRatio(54f / 34f)
                        // Bleed the ball off the right edge.
                        .offset(x = HeroArtWidth * 0.18f)
                        .graphicsLayer {
                            translationX = -(1f - travel.value) * size.width * 1.1f
                            alpha = travel.value
                        },
                )
            }
            }
            Column(
                Modifier.padding(horizontal = DesiTheme.space.s6),
                verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s3),
            ) {
                Text(stringResource(Res.string.signin_hero_title), style = DesiTheme.type.scoreXl, color = colors.onBrandStrong)
                Text(
                    stringResource(Res.string.signin_hero_subtitle),
                    style = DesiTheme.type.bodyLg,
                    color = colors.onBrandStrong.copy(alpha = 0.78f),
                )
            }
        }
    }
}

private val HeroArtWidth = 300.dp
private val HeroArtHeight = 190.dp

@Composable
private fun FormTitle(title: StringResource, hint: String? = null) = FormTitle(stringResource(title), hint)

@Composable
private fun FormTitle(title: String, hint: String? = null) {
    Column(
        verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s1),
        modifier = Modifier.padding(bottom = DesiTheme.space.s2),
    ) {
        Text(title, style = DesiTheme.type.titleLg, color = DesiTheme.colors.ink)
        if (hint != null) Text(hint, style = DesiTheme.type.body, color = DesiTheme.colors.muted)
    }
}

/**
 * The first form's title: what the link the app was opened with leads to, so a shared invite or match doesn't
 * look broken (#254), or the form's usual title without one.
 */
@Composable
private fun StartTitle(link: SignInLink?, title: StringResource, hint: String) = when (link) {
    null -> FormTitle(title, hint)
    else -> FormTitle(
        when (link) {
            is SignInLink.JoinTeam -> link.teamName?.let { stringResource(Res.string.signin_link_join_team, it) }
                ?: stringResource(Res.string.signin_link_join_code, link.code)
            is SignInLink.Match -> if (link.teamA != null && link.teamB != null) {
                stringResource(Res.string.signin_link_match_teams, link.teamA, link.teamB)
            } else {
                stringResource(Res.string.signin_link_match)
            }
            is SignInLink.Tournament -> link.name?.let { stringResource(Res.string.signin_link_tournament_named, it) }
                ?: stringResource(Res.string.signin_link_tournament)
        },
        stringResource(Res.string.signin_link_hint),
    )
}

@Composable
private fun PhoneForm(state: SignInUiState, providers: List<SocialProvider>, actions: SignInActions) {
    val enabled = state.inProgress == null
    val prefix = stringResource(Res.string.common_phone_prefix)
    var digits by rememberSaveable { mutableStateOf("") }
    val complete = digits.length == PHONE_DIGITS
    val send = { if (complete) actions.onSendCode("$prefix$digits") }

    StartTitle(state.link, Res.string.signin_phone_title, stringResource(Res.string.signin_phone_hint))
    PhoneNumberField(
        value = digits,
        onValueChange = { digits = it },
        label = stringResource(Res.string.signin_phone_label),
        countryCode = prefix,
        countryLabel = stringResource(Res.string.common_phone_country),
        placeholder = stringResource(Res.string.common_phone_placeholder),
        length = PHONE_DIGITS,
        enabled = enabled,
        error = state.error?.takeIf { it == SignInError.PHONE_INVALID }?.let { stringResource(it.label) },
        onDone = send,
    )
    PrimaryButton(
        text = stringResource(Res.string.signin_send_code),
        onClick = send,
        loading = state.inProgress == SignInMethod.PHONE,
        enabled = enabled && complete,
        trailingIcon = DesiIcons.Forward,
        modifier = Modifier.fillMaxWidth(),
    )
    Feedback(state)

    OtherWays {
        ProviderButtons(state, providers, actions.onSocialSignIn)
        EmailButton(state, actions.onOpenEmail)
    }
    LegalNote()
}

/** For builds without phone sign-in: Google (and Apple on iOS) lead, right under the hero, then email. */
@Composable
private fun SocialForm(state: SignInUiState, providers: List<SocialProvider>, actions: SignInActions) {
    StartTitle(state.link, Res.string.signin_social_title, stringResource(Res.string.signin_social_hint))
    ProviderButtons(state, providers, actions.onSocialSignIn)
    EmailButton(state, actions.onOpenEmail)
    Feedback(state)
    LegalNote()
}

@Composable
private fun EmailButton(state: SignInUiState, onClick: () -> Unit) {
    GhostButton(
        text = stringResource(Res.string.signin_continue_with_email),
        onClick = onClick,
        leadingIcon = DesiIcons.Mail,
        enabled = state.inProgress == null,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Email and password, to sign in or to make an account, as its own step: a green header with back, the
 * fields, then the button and the switch between the two pinned above the keyboard, so nothing needs
 * scrolling to reach (#69). What's typed lives in the ViewModel, so it survives rotation.
 */
@Composable
private fun EmailStep(state: SignInUiState, actions: SignInActions) {
    val mode = state.emailMode ?: return
    val creating = mode == EmailMode.CREATE
    val enabled = state.inProgress == null
    val colors = DesiTheme.colors
    val canSubmit = state.email.isNotBlank() && state.password.isNotEmpty()
    val submit = { if (canSubmit) actions.onSubmitEmail() }
    val fieldError = { error: SignInError -> state.error?.takeIf { it == error }?.let { it.label } }

    Column(Modifier.fillMaxSize().background(colors.surface).imePadding()) {
        BrandStatusBar()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            BrandHeader(
                title = stringResource(if (creating) Res.string.signin_email_create_title else Res.string.signin_email_title),
                subtitle = stringResource(if (creating) Res.string.signin_email_create_hint else Res.string.signin_email_hint),
                onBack = actions.onCloseEmail,
            )
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(DesiTheme.space.screen),
                verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s4),
            ) {
                DesiTextField(
                    value = state.email,
                    onValueChange = actions.onEmailChange,
                    label = stringResource(Res.string.signin_email_label),
                    placeholder = stringResource(Res.string.signin_email_placeholder),
                    leadingIcon = DesiIcons.Mail,
                    enabled = enabled,
                    error = fieldError(SignInError.EMAIL_INVALID)?.let { stringResource(it) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                    modifier = Modifier.semantics { contentType = ContentType.EmailAddress },
                )
                PasswordField(
                    value = state.password,
                    onValueChange = actions.onPasswordChange,
                    label = stringResource(Res.string.signin_password_label),
                    showLabel = stringResource(Res.string.signin_password_show),
                    hideLabel = stringResource(Res.string.signin_password_hide),
                    supportingText = if (creating) stringResource(Res.string.signin_password_hint) else null,
                    error = (fieldError(SignInError.PASSWORD_TOO_SHORT) ?: fieldError(SignInError.PASSWORD_EDGE_SPACE))?.let { stringResource(it) },
                    enabled = enabled,
                    newPassword = creating,
                    onDone = submit,
                )
                if (!creating) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        LinkButton(Res.string.signin_forgot_password, enabled, actions.onForgotPassword)
                    }
                }
                Feedback(state)
            }
        }
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = DesiTheme.space.screen)
                .padding(top = DesiTheme.space.s3, bottom = DesiTheme.space.s2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PrimaryButton(
                text = stringResource(if (creating) Res.string.signin_email_create_submit else Res.string.signin_email_submit),
                onClick = submit,
                loading = state.inProgress == SignInMethod.EMAIL,
                enabled = enabled && canSubmit,
                trailingIcon = DesiIcons.Forward,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (creating) Res.string.signin_email_have_account else Res.string.signin_email_new_here),
                    style = DesiTheme.type.body,
                    color = colors.muted,
                )
                LinkButton(if (creating) Res.string.signin_email_submit else Res.string.signin_email_create_submit, enabled) {
                    actions.onEmailModeChange(if (creating) EmailMode.SIGN_IN else EmailMode.CREATE)
                }
            }
        }
    }
}

@Composable
private fun ProviderButtons(
    state: SignInUiState,
    providers: List<SocialProvider>,
    onSocialSignIn: (SocialProvider) -> Unit,
) {
    providers.forEach { provider ->
        TonalButton(
            text = stringResource(Res.string.signin_continue_with, provider.displayName),
            onClick = { onSocialSignIn(provider) },
            leadingIcon = if (provider == SocialProvider.GOOGLE) DesiIllustrations.GoogleLogo else null,
            tintLeadingIcon = false,
            enabled = state.inProgress == null,
            loading = state.inProgress?.name == provider.name,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Secondary sign-in options under a quiet label, spaced away from the main action. */
@Composable
private fun OtherWays(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = DesiTheme.space.s4),
        verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.signin_other_ways).uppercase(),
            style = DesiTheme.type.label,
            color = DesiTheme.colors.muted,
        )
        content()
    }
}

@Composable
private fun CodeForm(
    state: SignInUiState,
    onVerifyCode: (String) -> Unit,
    onChangeNumber: () -> Unit,
    onResend: (String) -> Unit,
) {
    val step = state.phoneStep as? PhoneStep.EnterCode ?: return
    val enabled = state.inProgress == null
    var code by rememberSaveable(step.verificationId) { mutableStateOf("") }

    FormTitle(Res.string.signin_code_title, stringResource(Res.string.signin_code_hint, step.phoneNumber))
    OtpField(
        value = code,
        onValueChange = {
            code = it
            // Submit as soon as the last digit is typed or pasted.
            if (it.length == 6) onVerifyCode(it)
        },
        enabled = enabled,
        isError = state.error == SignInError.CODE_WRONG || state.error == SignInError.CODE_EXPIRED,
    )
    PrimaryButton(
        text = stringResource(Res.string.signin_verify),
        onClick = { onVerifyCode(code) },
        loading = state.inProgress == SignInMethod.PHONE,
        enabled = enabled && code.length == 6,
        trailingIcon = DesiIcons.Forward,
        modifier = Modifier.fillMaxWidth(),
    )
    Feedback(state)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        LinkButton(Res.string.signin_change_number, enabled, onChangeNumber)
        LinkButton(Res.string.signin_resend_code, enabled) { onResend(step.phoneNumber) }
    }
}

/** Errors that belong to a field are shown on that field; everything else shows here. */
@Composable
private fun Feedback(state: SignInUiState) {
    val colors = DesiTheme.colors
    state.error?.takeIf { !it.isFieldError }?.let {
        ErrorBanner(stringResource(it.label))
    }
    state.message?.let { message ->
        val text = when (message) {
            is SignInMessage.CodeSent -> stringResource(Res.string.signin_code_sent, message.phoneNumber)
            is SignInMessage.ResetSent -> stringResource(Res.string.signin_reset_sent, message.email)
        }
        Text(text, style = DesiTheme.type.body, color = colors.brand)
    }
}

@Composable
private fun LinkButton(text: StringResource, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(text), style = DesiTheme.type.button, color = if (enabled) DesiTheme.colors.brand else DesiTheme.colors.muted)
    }
}

// Previews: sample phone number only; all labels come from string resources.

private const val PreviewNumber = "+919876543210"

@Composable
private fun SignInPreview(state: SignInUiState, darkTheme: Boolean = false, phoneEnabled: Boolean = true) =
    DesiTheme(darkTheme = darkTheme) {
        SignInContent(state, listOf(SocialProvider.GOOGLE), phoneEnabled, SignInActions())
    }

@Preview
@Composable
private fun SignInPhonePreview() = SignInPreview(SignInUiState())

@Preview
@Composable
private fun SignInSocialOnlyPreview() = SignInPreview(SignInUiState(), phoneEnabled = false)

@Preview
@Composable
private fun SignInEmailPreview() =
    SignInPreview(SignInUiState(emailMode = EmailMode.SIGN_IN, email = "rohan@example.com"), phoneEnabled = false)

@Preview
@Composable
private fun SignInResetSentPreview() = SignInPreview(
    SignInUiState(emailMode = EmailMode.SIGN_IN, email = "rohan@example.com", message = SignInMessage.ResetSent("rohan@example.com")),
    darkTheme = true,
    phoneEnabled = false,
)

@Preview
@Composable
private fun SignInEmailCreatePreview() = SignInPreview(
    SignInUiState(emailMode = EmailMode.CREATE, error = SignInError.EMAIL_IN_USE),
    darkTheme = true,
    phoneEnabled = false,
)

@Preview
@Composable
private fun SignInFromInvitePreview() =
    SignInPreview(SignInUiState(link = SignInLink.JoinTeam("QKELMG", teamName = "Wakad Warriors")), phoneEnabled = false)

@Preview
@Composable
private fun SignInFromMatchLinkDarkPreview() =
    SignInPreview(SignInUiState(link = SignInLink.Match()), darkTheme = true, phoneEnabled = false)

@Preview
@Composable
private fun SignInPhoneDarkPreview() = SignInPreview(SignInUiState(), darkTheme = true)

@Preview
@Composable
private fun SignInSendingPreview() = SignInPreview(SignInUiState(inProgress = SignInMethod.PHONE))

@Preview
@Composable
private fun SignInGoogleNotSetUpPreview() = SignInPreview(SignInUiState(error = SignInError.METHOD_DISABLED))

@Preview
@Composable
private fun SignInCodePreview() = SignInPreview(
    SignInUiState(
        phoneStep = PhoneStep.EnterCode(PreviewNumber, verificationId = "preview"),
        message = SignInMessage.CodeSent(PreviewNumber),
    ),
)

@Preview
@Composable
private fun SignInWrongCodePreview() = SignInPreview(
    SignInUiState(phoneStep = PhoneStep.EnterCode(PreviewNumber, verificationId = "preview"), error = SignInError.CODE_WRONG),
    darkTheme = true,
)
