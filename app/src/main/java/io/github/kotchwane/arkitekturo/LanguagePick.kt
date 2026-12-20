package io.github.kotchwane.arkitekturo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The first launch after a fresh install: the question and the two languages, nothing else (the user, 2026-12-19). The
 * phone's language decides which comes first ([esperantoFirst]) and the question's language ([askInEsperanto]: French
 * unless the phone is in Esperanto); a tap opens the app in that language. Changed later in À propos, or in Android's "App languages".
 */
@Composable
fun LanguagePick(esperantoFirst: Boolean, askInEsperanto: Boolean, onPick: (eo: Boolean) -> Unit) {
    val choices = listOf("Français (original)" to false, "Esperanto" to true).let { if (esperantoFirst) it.reversed() else it }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 360.dp).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(if (askInEsperanto) "Elektu vian lingvon" else "Choisissez votre langue", fontFamily = Garamond,
                fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(32.dp))
            for ((label, eo) in choices) {
                OutlinedButton(onClick = { onPick(eo) }, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(label, fontFamily = Garamond, fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(vertical = 6.dp))
                }
            }
        }
    }
}
