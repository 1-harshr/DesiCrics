package com.harsh.desicrics.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import com.harsh.desicrics.data.SafetyRepository
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Opens the privacy policy and the terms, which are web pages (web/public) so they can be read without the app. */
class LegalPages(val privacy: () -> Unit, val terms: () -> Unit)

@Composable
fun rememberLegalPages(): LegalPages {
    val uris = LocalUriHandler.current
    return remember(uris) {
        // Looked up on the tap, so previews and screenshot tests need no Koin.
        fun open(link: (SafetyRepository) -> String): () -> Unit = {
            runCatching { uris.openUri(link(KoinPlatform.getKoin().get<SafetyRepository>())) }
        }
        LegalPages(privacy = open { it.privacyLink }, terms = open { it.termsLink })
    }
}

/** Under the sign-in buttons: what signing in agrees to, with both pages a tap away. */
@Composable
fun LegalNote() {
    val legal = rememberLegalPages()
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.legal_note),
            style = DesiTheme.type.caption,
            color = DesiTheme.colors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = legal.terms) { Text(stringResource(Res.string.legal_terms), style = DesiTheme.type.caption, color = DesiTheme.colors.brand) }
            TextButton(onClick = legal.privacy) { Text(stringResource(Res.string.legal_privacy), style = DesiTheme.type.caption, color = DesiTheme.colors.brand) }
        }
    }
}
