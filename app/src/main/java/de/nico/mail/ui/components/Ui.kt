package de.nico.mail.ui.components

import de.nico.mail.ui.Yellow
import de.nico.mail.ui.Red
import de.nico.mail.security.domain.Risk
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.lerp
import de.nico.mail.ui.tint
import androidx.compose.material3.ButtonDefaults
import de.nico.mail.ui.Black
import de.nico.mail.settings.domain.AccountLook
import de.nico.mail.sender.domain.accountTag
import androidx.compose.ui.text.TextStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box as Area
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import de.nico.mail.sender.domain.LogoSources
import de.nico.mail.sender.domain.providerDomain
import de.nico.mail.sender.infrastructure.AccountImages
import de.nico.mail.sender.infrastructure.Contacts
import de.nico.mail.sender.infrastructure.Logos
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Green
import de.nico.mail.ui.GreenDark
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Line
import de.nico.mail.ui.Panel
import de.nico.mail.ui.White

fun Modifier.horizontalScrollable(): Modifier = composed { horizontalScroll(rememberScrollState()) }

fun Modifier.verticalScrollable(): Modifier = composed { verticalScroll(rememberScrollState()) }

/** Abgegrenzte Fläche wie im Entwurf. */
fun Modifier.panel(radius: Int = 14, color: Color = Panel): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(color).border(1.dp, Line, shape)
}

@Composable
fun Header(title: String, back: () -> Unit, tap: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
        Text(title, Modifier.weight(1f).then(if (tap == null) Modifier else Modifier.clickable(onClick = tap)).padding(start = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        actions()
    }

/** Verlauf für Rahmen und Flächen der hervorgehobenen Pillen. */
val PillBorder: Brush get() = Brush.linearGradient(listOf(Green.copy(alpha = 0.4f), tint(0.4f).copy(alpha = 0.13f), Green.copy(alpha = 0.27f)))

val PillFill: Brush get() = Brush.linearGradient(listOf(tint(0.18f), tint(0.09f)))

@Composable
fun GradientPill(modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(
        modifier.clip(CircleShape).background(PillFill).border(1.dp, PillBorder, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }

/** Zählt bei geänderten eigenen Bildern hoch, damit sie neu gezeichnet werden. */
var imageVersion by mutableIntStateOf(0)

/** Spiegelt die Einstellung, damit jedes Absenderbild sie kennt. */
var contactPhotos by mutableStateOf(false)

/** Schalter für Kontaktfotos: fragt beim Einschalten nach der Berechtigung. */
@Composable
fun rememberContactPhotos(model: AppModel): (Boolean) -> Unit {
    val context = LocalContext.current
    fun save(on: Boolean) {
        Contacts.reset()
        model.saveSettings(model.settings.copy(contactPhotos = on))
        imageVersion++
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save(true) else model.fail("Ohne Zugriff auf die Kontakte gibt es keine Kontaktfotos")
    }
    return { on -> if (on && !Contacts.allowed(context)) request.launch(android.Manifest.permission.READ_CONTACTS) else save(on) }
}

/** Dünner Balken mit wanderndem Licht; überall derselbe statt eines Kreises. */
@Composable
fun LoadingBar(modifier: Modifier = Modifier, color: Color = lerp(Green, White, 0.3f), base: Color = GreenDark) {
    val x by rememberInfiniteTransition(label = "laden").animateFloat(
        -0.4f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing)), label = "licht",
    )
    Canvas(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp).height(3.dp).clip(CircleShape)) {
        drawRect(base)
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent), x * size.width, (x + 0.4f) * size.width),
            topLeft = Offset(x * size.width, 0f), size = Size(size.width * 0.4f, size.height),
        )
    }
}

/**
 * Konto: Logo des Anbieters und eigenes Bild, je nach Wahl eines groß und das andere klein unten rechts.
 * Ohne eigenes Bild unterscheidet ein Kürzel die Konten desselben Anbieters.
 */
@Composable
fun AccountImage(model: AppModel, email: String, size: Int) {
    val context = LocalContext.current
    val logos = model.settings.logos
    val images by produceState<Pair<ImageBitmap?, ImageBitmap?>>(null to null, email, logos, model.iconVersion) {
        value = withContext(Dispatchers.IO) {
            val own = runCatching { AccountImages.load(context, email)?.asImageBitmap() }.getOrNull()
            val logo = runCatching { if (logos) Logos.fetch(context, listOf(providerDomain(email)), true) else null }.getOrNull()
            own to logo
        }
    }
    val (own, logo) = images
    val look = AccountLook.entries.firstOrNull { it.name == model.settings.accountLooks[email] } ?: AccountLook.LOGO_BIG
    val (main, badge) = when {
        own == null -> logo to null
        logo == null || look == AccountLook.PICTURE -> own to null
        look == AccountLook.LOGO -> logo to null
        look == AccountLook.PICTURE_BIG -> own to logo
        else -> logo to own
    }
    // Nur ohne eigenes Bild braucht es das Kürzel
    val tag = if (own == null) accountTag(email, model.accounts.map { it.email }) else null
    val small = (size * 0.5f).dp
    Box(Modifier.size(size.dp)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(if (main != null) White else GreenDark), contentAlignment = Alignment.Center) {
            if (main != null) Image(main, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else Text(email.take(1).uppercase(), color = Green, fontWeight = FontWeight.Bold, fontSize = (size * 0.42f).sp)
        }
        if (badge != null || tag != null) Box(
            Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(small).clip(CircleShape)
                .background(Black).padding(1.5.dp).clip(CircleShape).background(if (badge != null) White else Green),
            contentAlignment = Alignment.Center,
        ) {
            if (badge != null) Image(badge, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else Text(
                tag.orEmpty(), color = Black, fontWeight = FontWeight.Bold, maxLines = 1,
                style = TextStyle(fontSize = (size * 0.24f).sp, lineHeight = (size * 0.24f).sp),
            )
        }
    }
}

/** Knopf mit Icon und klarem Rand. */
@Composable
fun ActionButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) =
    OutlinedButton(
        onClick, modifier.heightIn(min = 44.dp), enabled = enabled, shape = RoundedCornerShape(12.dp),
        colors = if (tint == null) ButtonDefaults.outlinedButtonColors() else ButtonDefaults.outlinedButtonColors(contentColor = tint),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }

@Composable
fun ActionRow(content: @Composable () -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

/**
 * Umschalter, dessen Markierung weich zur Auswahl gleitet. Gedrückt halten hebt sie an,
 * ziehen nimmt sie mit; losgelassen rastet sie auf der nächsten Seite ein.
 */
@Composable
fun Segmented(
    options: List<String>, selected: Int, modifier: Modifier = Modifier, shrink: () -> Float = { 0f },
    /** Quadratisches erstes Element innerhalb der Pille; bekommt seine Kantenlänge. */
    leading: (@Composable (Dp) -> Unit)? = null, pick: (Int) -> Unit,
) = Row(modifier.fillMaxWidth().clip(CircleShape).background(Panel).border(1.5.dp, tint(0.36f), CircleShape).padding(4.dp - 1.dp * shrink())) {
    if (leading != null) leading(42.dp - 12.dp * shrink())
    BoxWithConstraints(Modifier.weight(1f)) {
        // Folgt dem Finger Stück für Stück, ohne eigene Animation
        val small = shrink()
        val height = 42.dp - 12.dp * small
        val width = maxWidth / options.size
        val density = LocalDensity.current
        val segment = with(density) { width.toPx() }
        var touched by remember { mutableStateOf(false) }
        var drag by remember { mutableStateOf<Float?>(null) }
        // Bleibt nach dem Loslassen dort, bis die neue Auswahl angekommen ist
        var released by remember(selected) { mutableStateOf<Int?>(null) }
        val hover = drag?.let { (it / segment).roundToInt().coerceIn(0, options.size - 1) }
        val target = hover ?: released ?: selected
        val x by animateDpAsState(
            drag?.let { with(density) { it.toDp() } } ?: (width * target),
            if (drag != null) snap() else spring(dampingRatio = 0.75f, stiffness = 450f), label = "pill",
        )
        val lift by animateFloatAsState(if (touched) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "lift")
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(hover) { if (hover != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        val choose by rememberUpdatedState(pick)
        val current by rememberUpdatedState(selected)
        Area(
            Modifier.offset(x = x).width(width).height(height)
                .graphicsLayer {
                    scaleX = 1f + 0.04f * lift
                    scaleY = 1f + 0.12f * lift
                }
                .clip(CircleShape).background(GreenDark).border(1.dp, Green.copy(alpha = 0.55f * lift), CircleShape),
        )
        Row(
            Modifier.pointerInput(options.size, segment) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touched = true
                    var moving = false
                    var last = down.position.x
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (moving) change.consume()
                            break
                        }
                        last = change.position.x
                        if (!moving && kotlin.math.abs(last - down.position.x) > viewConfiguration.touchSlop) moving = true
                        if (moving) {
                            // Die Pille liegt mittig unter dem Finger
                            drag = (last - segment / 2).coerceIn(0f, segment * (options.size - 1))
                            change.consume()
                        }
                    }
                    if (moving) {
                        val to = (last / segment).toInt().coerceIn(0, options.size - 1)
                        released = to
                        if (to != current) choose(to)
                    }
                    drag = null
                    touched = false
                }
            },
        ) {
            options.forEachIndexed { i, label ->
                val color by animateColorAsState(if (target == i) Green else Grey, label = "text")
                Area(
                    Modifier.weight(1f).height(height).clip(CircleShape).clickable { choose(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = (16f - 3f * small).sp, maxLines = 1) }
            }
        }
    }
}

@Composable
fun Input(label: String, value: String, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )

/** Schalter, dessen Knopf auch im ausgeschalteten Zustand zu sehen ist. */
@Composable
fun MailSwitch(on: Boolean, set: (Boolean) -> Unit) = androidx.compose.material3.Switch(
    on, set,
    colors = androidx.compose.material3.SwitchDefaults.colors(
        uncheckedThumbColor = Grey, uncheckedTrackColor = Panel, uncheckedBorderColor = Color(0xFF5A5A5A),
    ),
)

@Composable
fun Section(title: String) =
    Text(title, Modifier.padding(top = 18.dp, bottom = 4.dp), color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)

/** Gedeckte Farben, je Absender immer dieselbe. */
private val avatarColors = listOf(
    Color(0xFF94B872), Color(0xFF7FA8B8), Color(0xFFB8A072), Color(0xFFA892C0),
    Color(0xFFC08E86), Color(0xFF7DB8A2), Color(0xFF8E9CC4), Color(0xFFB8849E),
)

@Composable
fun Avatar(
    name: String, address: String, logos: Boolean, size: Int = 40, contact: Boolean = true,
    risk: Risk = Risk.NONE, trusted: Boolean = false,
) = Box(Modifier.size(size.dp)) {
    Picture(name, address, logos, size, contact)
    // Das Zeichen malt die App über den Rand hinaus; ein Absenderbild kann es so nicht nachmachen
    val mark = when {
        risk == Risk.DANGER -> Triple(Icons.Rounded.GppBad, Red, "Gefährlich")
        risk == Risk.SUSPECT -> Triple(Icons.Rounded.GppMaybe, Yellow, "Vermutlich Spam")
        trusted -> Triple(Icons.Rounded.VerifiedUser, Green, "Vertrauter Absender")
        else -> null
    }
    if (mark != null) Box(
        Modifier.align(Alignment.TopStart).offset((-size * 0.12f).dp, (-size * 0.1f).dp).size((size * 0.46f).dp)
            .clip(CircleShape).background(Black).border(1.dp, mark.second.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(mark.first, mark.third, Modifier.size((size * 0.3f).dp), tint = mark.second) }
}

@Composable
private fun Picture(name: String, address: String, logos: Boolean, size: Int, contact: Boolean) {
    val context = LocalContext.current
    val domains = remember(address, logos) { if (logos) LogoSources.domains(address) else emptyList() }
    val version = imageVersion
    // Bei verdächtigen Mails kein Kontaktfoto: eine gefälschte Adresse darf nicht vertraut aussehen
    val contacts = contact && contactPhotos
    val start = (if (contacts) Contacts.cached(address)?.let { it.asImageBitmap() to true } else null)
        ?: Logos.cached(domains)?.let { it to false }
    val loaded by produceState(start, domains, address, version, contacts) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                // Ein selbst gewähltes Logo geht immer vor, dann das Kontaktfoto
                AccountImages.load(context, AccountImages.sender(address))?.asImageBitmap()?.let { it to false }
                    ?: (if (contacts) Contacts.photo(context, address)?.asImageBitmap()?.let { it to true } else null)
                    ?: if (domains.isEmpty()) null else Logos.fetch(context, domains, true)?.let { it to false }
            }.getOrNull()
        }
    }
    val image = loaded?.first
    val photo = loaded?.second == true
    val tint = avatarColors[Math.floorMod(address.lowercase().hashCode(), avatarColors.size)]
    // Logos bekommen einen hellen Grund, damit dunkle Zeichen sichtbar bleiben
    val background = if (image != null) Brush.linearGradient(listOf(White, White))
    else Brush.linearGradient(listOf(tint.copy(alpha = 0.38f), tint.copy(alpha = 0.14f)))
    Box(Modifier.size(size.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = if (photo) ContentScale.Crop else ContentScale.Fit)
        else Text(name.trim('"', '\'', ' ').take(1).uppercase(), color = tint, fontWeight = FontWeight.Bold, fontSize = (size * 0.42f).sp)
    }
}
