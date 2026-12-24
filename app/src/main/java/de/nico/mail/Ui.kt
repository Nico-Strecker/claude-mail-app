package de.nico.mail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun Modifier.horizontalScrollable(): Modifier = composed { horizontalScroll(rememberScrollState()) }
fun Modifier.verticalScrollable(): Modifier = composed { verticalScroll(rememberScrollState()) }

/** Abgegrenzte Fläche wie im Entwurf. */
fun Modifier.panel(radius: Int = 14, color: Color = Panel): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(color).border(1.dp, Line, shape)
}

@Composable
fun Header(title: String, back: () -> Unit, actions: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
        Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        actions()
    }

/** Knopf mit Icon und klarem Rand. */
@Composable
fun ActionButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 44.dp), enabled = enabled, shape = RoundedCornerShape(12.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }

@Composable
fun ActionRow(content: @Composable () -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) =
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(Panel).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp))
                    .background(if (selected == i) GreenDark else Panel).clickable { pick(i) },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (selected == i) Green else Grey, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }

@Composable
fun Input(label: String, value: String, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )

@Composable
fun Section(title: String) =
    Text(title, Modifier.padding(top = 18.dp, bottom = 4.dp), color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)

@Composable
fun Avatar(name: String, address: String, logos: Boolean, size: Int = 40) {
    val context = LocalContext.current
    val domain = if (logos) Logos.domain(address) else null
    val logo by produceState(domain?.let { Logos.cached(it) }, domain) {
        value = domain?.let { withContext(Dispatchers.IO) { runCatching { Logos.fetch(context, it) }.getOrNull() } }
    }
    val image = logo
    Box(Modifier.size(size.dp).clip(CircleShape).background(Panel), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Text(name.trim('"', '\'', ' ').take(1).uppercase(), color = Green, fontWeight = FontWeight.Bold)
    }
}
