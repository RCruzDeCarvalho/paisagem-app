package pt.ricardo.paisagem

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val EnterEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun PaisagemApp(incoming: Uri?, onIncomingConsumed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val reduced = rememberReducedMotion()

    var src by remember { mutableStateOf<Bitmap?>(null) }
    var p by remember { mutableStateOf(Params()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var swatches by remember { mutableStateOf(emptyList<Int>()) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<Updater.Update?>(null) }

    fun open(uri: Uri) {
        scope.launch {
            loading = true
            try {
                val b = withContext(Dispatchers.IO) { Io.load(ctx, uri) }
                val sw = withContext(Dispatchers.Default) { Render.swatches(b) }
                src = b
                swatches = sw
                p = p.copy(cropPos = 0.5f, color = sw.first())
            } catch (e: Throwable) {
                snack.showSnackbar("Não consegui abrir esta imagem.")
            } finally {
                loading = false
            }
        }
    }

    fun export(share: Boolean) {
        val s = src ?: return
        scope.launch {
            busy = true
            try {
                val out = withContext(Dispatchers.Default) { Render.render(s, p, Render.MAX_SIDE) }
                if (share) {
                    val uri = withContext(Dispatchers.IO) { Io.forSharing(ctx, out) }
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("image/jpeg")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(send, "Partilhar imagem"))
                } else {
                    withContext(Dispatchers.IO) { Io.saveToGallery(ctx, out) }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    snack.showSnackbar("Guardada em Imagens › Paisagem")
                }
                out.recycle()
            } catch (e: Throwable) {
                snack.showSnackbar("Não consegui criar a imagem. ${e.message ?: ""}".trim())
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let { open(it) } }
    val pick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }

    LaunchedEffect(incoming) {
        incoming?.let { open(it); onIncomingConsumed() }
    }
    LaunchedEffect(Unit) { update = withContext(Dispatchers.IO) { Updater.check() } }
    LaunchedEffect(src, p) {
        val s = src ?: return@LaunchedEffect
        delay(30) // junta os passos de um slider arrastado
        preview = withContext(Dispatchers.Default) { Render.render(s, p, 1280) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (src != null) ActionBar(
                busy = busy,
                onRotate = {
                    val s = src ?: return@ActionBar
                    scope.launch {
                        val r = withContext(Dispatchers.Default) { Io.rotate(s) }
                        src = r
                        p = p.copy(cropPos = 0.5f)
                    }
                },
                onPick = pick,
                onShare = { export(true) },
                onSave = { export(false) },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                Text("Paisagem", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            update?.let { u -> UpdateBanner(u) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.LATEST_APK))) } }

            AnimatedContent(
                targetState = src == null,
                transitionSpec = {
                    if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                    else (fadeIn(tween(300, easing = EnterEase)) +
                        slideInVertically(tween(300, easing = EnterEase)) { it / 12 } +
                        scaleIn(tween(300, easing = EnterEase), initialScale = 0.97f)) togetherWith fadeOut(tween(150))
                },
                label = "ecra",
            ) { empty ->
                if (empty) EmptyState(loading, pick)
                else Editor(src!!, preview, p, swatches) { p = it }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun UpdateBanner(u: Updater.Update, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Há uma versão nova (${u.versionName})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClick) { Text("Descarregar") }
        }
    }
}

@Composable
private fun EmptyState(loading: Boolean, onPick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fotografia ao alto dentro de um quadro ao baixo
        Canvas(Modifier.fillMaxWidth(0.8f).aspectRatio(16f / 9f)) {
            val r = CornerRadius(14.dp.toPx())
            drawRoundRect(
                color = cs.outline,
                cornerRadius = r,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
            )
            val ph = size.height * 0.78f
            val pw = ph * 0.66f
            val tl = Offset((size.width - pw) / 2f, (size.height - ph) / 2f)
            drawRoundRect(cs.primaryContainer, tl, Size(pw, ph), CornerRadius(8.dp.toPx()))
            drawCircle(cs.secondary, radius = pw * 0.13f, center = Offset(tl.x + pw * 0.68f, tl.y + ph * 0.3f))
            val base = tl.y + ph * 0.82f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(tl.x + pw * 0.08f, base)
                lineTo(tl.x + pw * 0.38f, tl.y + ph * 0.5f)
                lineTo(tl.x + pw * 0.56f, tl.y + ph * 0.66f)
                lineTo(tl.x + pw * 0.7f, tl.y + ph * 0.56f)
                lineTo(tl.x + pw * 0.92f, base)
                close()
            }
            drawPath(path, cs.primary)
        }
        Spacer(Modifier.height(28.dp))
        Text("Fotografia ao alto, quadro ao baixo", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Escolhe uma imagem e decide como encher os lados. Também podes partilhá-la da galeria para aqui.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(24.dp))
        if (loading) CircularProgressIndicator()
        else {
            val (src, press) = rememberPress()
            Button(onClick = onPick, interactionSource = src, modifier = Modifier.height(52.dp).then(press)) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Escolher imagem")
            }
        }
    }
}

@Composable
private fun Editor(src: Bitmap, preview: Bitmap?, p: Params, swatches: List<Int>, onChange: (Params) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cur by rememberUpdatedState(p)
    Column {
        // Pré-visualização (no recorte, arrasta-se para enquadrar)
        val dragMod = if (p.mode == Mode.CROP) {
            Modifier.pointerInput(src, p.ratio) {
                val (travel, vertical) = Render.cropTravel(src, p.ratio)
                var pos = cur.cropPos
                detectDragGestures(onDragStart = { pos = cur.cropPos }) { change, drag ->
                    change.consume()
                    if (travel <= 0.001f) return@detectDragGestures
                    val d = if (vertical) drag.y / size.height else drag.x / size.width
                    pos = (pos - d / travel).coerceIn(0f, 1f)
                    onChange(cur.copy(cropPos = pos))
                }
            }
        } else Modifier

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(p.ratio.v)
                .clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceVariant)
                .then(dragMod)
                .semantics { contentDescription = "Pré-visualização em ${p.ratio.label}" }
        ) {
            preview?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        val (ow, oh) = Render.outputSize(src, p, Render.MAX_SIDE)
        Text(
            if (p.mode == Mode.CROP) "Arrasta a imagem para escolher o enquadramento  ·  $ow × $oh px"
            else "$ow × $oh px",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp)
        )

        SectionTitle("Proporção")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RATIOS.forEach { r ->
                FilterChip(
                    selected = p.ratio == r,
                    onClick = { onChange(p.copy(ratio = r)) },
                    label = { Text(r.label) },
                    modifier = Modifier.height(40.dp)
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        SectionTitle("Como encher")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Mode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = p.mode == m,
                    onClick = { onChange(p.copy(mode = m)) },
                    shape = SegmentedButtonDefaults.itemShape(i, Mode.entries.size),
                    icon = {},
                    label = { Text(m.label, maxLines = 1) }
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        Column(Modifier.fillMaxWidth().animateContentSize(tween(220, easing = EnterEase))) {
            when (p.mode) {
                Mode.BLUR -> {
                    LabeledSlider("Desfoque", p.blur, 0f..1f, "${(p.blur * 100).roundToInt()} %") { onChange(p.copy(blur = it)) }
                    LabeledSlider("Escurecer fundo", p.dim, 0f..0.7f, "${(p.dim * 100).roundToInt()} %") { onChange(p.copy(dim = it)) }
                    FrameOptions(p, onChange)
                }
                Mode.COLOR -> {
                    Text("Cor do fundo", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        swatches.forEach { c -> Swatch(c, p.color == c) { onChange(p.copy(color = c)) } }
                    }
                    Text(
                        "As primeiras cores vêm da própria imagem.",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    FrameOptions(p, onChange)
                }
                Mode.CROP -> {
                    LabeledSlider("Posição", p.cropPos, 0f..1f, positionLabel(src, p)) { onChange(p.copy(cropPos = it)) }
                }
                Mode.MIRROR -> {
                    Text(
                        "A imagem fica ao centro e os lados enchem-se com o seu reflexo. Resulta bem com céu, mar, relva ou paredes lisas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun positionLabel(src: Bitmap, p: Params): String {
    val vertical = Render.cropTravel(src, p.ratio).second
    return when {
        p.cropPos < 0.2f -> if (vertical) "em cima" else "à esquerda"
        p.cropPos > 0.8f -> if (vertical) "em baixo" else "à direita"
        else -> "ao centro"
    }
}

@Composable
private fun FrameOptions(p: Params, onChange: (Params) -> Unit) {
    LabeledSlider("Tamanho da imagem", p.scale, 0.6f..1f, "${(p.scale * 100).roundToInt()} %") { onChange(p.copy(scale = it)) }
    Row(
        Modifier.fillMaxWidth().height(56.dp).clickable { onChange(p.copy(shadow = !p.shadow)) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Sombra por trás da imagem", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = p.shadow, onCheckedChange = { onChange(p.copy(shadow = it)) })
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun Swatch(c: Int, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(c))
                .border(
                    if (selected) BorderStroke(3.dp, cs.primary) else BorderStroke(1.dp, cs.outlineVariant),
                    CircleShape
                )
        )
    }
}

@Composable
private fun ActionBar(
    busy: Boolean,
    onRotate: () -> Unit,
    onPick: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPick, enabled = !busy) { Icon(Icons.Filled.Add, "Outra imagem") }
            IconButton(onClick = onRotate, enabled = !busy) { Icon(Icons.Filled.Refresh, "Rodar 90 graus") }
            Spacer(Modifier.weight(1f))
            val (shareSrc, sharePress) = rememberPress()
            val (saveSrc, savePress) = rememberPress()
            OutlinedButton(onClick = onShare, enabled = !busy, interactionSource = shareSrc, modifier = Modifier.height(48.dp).then(sharePress)) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Partilhar")
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onSave, enabled = !busy, interactionSource = saveSrc, modifier = Modifier.height(48.dp).then(savePress)) {
                AnimatedContent(targetState = busy, label = "guardar") { b ->
                    if (b) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Guardar")
            }
        }
    }
}

/** Encolhe ligeiramente enquanto se carrega. */
@Composable
private fun rememberPress(): Pair<MutableInteractionSource, Modifier> {
    val reduced = rememberReducedMotion()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && !reduced) 0.97f else 1f, tween(120), label = "toque")
    return src to Modifier.graphicsLayer { scaleX = s; scaleY = s }
}
