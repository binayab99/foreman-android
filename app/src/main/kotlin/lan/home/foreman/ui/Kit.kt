package lan.home.foreman.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import lan.home.foreman.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import lan.home.foreman.Entry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lan.home.foreman.Api
import lan.home.foreman.App
import lan.home.foreman.Form
import lan.home.foreman.Kind
import lan.home.foreman.LocalApp
import lan.home.foreman.LocalEntry
import lan.home.foreman.b
import lan.home.foreman.enc
import lan.home.foreman.explain
import lan.home.foreman.list
import lan.home.foreman.o
import lan.home.foreman.s
import lan.home.foreman.ui.components.EmptyStateView
import lan.home.foreman.ui.components.ErrorView
import androidx.compose.material3.LoadingIndicator
import lan.home.foreman.ui.components.LoadingIndicator as LoadingPage
import lan.home.foreman.ui.components.PullablePage
import lan.home.foreman.ui.components.SiloTopBar
import lan.home.foreman.ui.settings.SettingsIndexedDropdownRow
import lan.home.foreman.ui.settings.SettingsSectionCard
import lan.home.foreman.ui.settings.SettingsStatusBanner
import lan.home.foreman.ui.settings.SettingsSwitchRow
import lan.home.foreman.ui.theme.SettingsDimens
import lan.home.foreman.ui.theme.SettingsTextStyles
import lan.home.foreman.ui.theme.SiloAccent
import lan.home.foreman.ui.theme.SiloCanvas
import lan.home.foreman.ui.theme.SiloOnSurface
import lan.home.foreman.ui.theme.TheatreGlassColors
import org.json.JSONObject
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.Animatable

/** What is behind every page, with the faint glow the official settings have. */
@Composable
fun Modifier.canvas() = background(SiloCanvas).background(Brush.verticalGradient(0f to SiloAccent.Blue.copy(alpha = 0.07f), 0.35f to Color.Transparent))

/** What a page shows, loaded from the server. */
class Loader<T : Any>(var fetch: suspend () -> T) {
    var data by mutableStateOf<T?>(null)
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    suspend fun reload() {
        busy = true
        try { data = fetch(); error = null } catch (e: CancellationException) { throw e } catch (e: Exception) { error = explain(e) } finally { busy = false }
    }
}

/** Loads when the page opens and when it is returned to; with [poll] also every so many ms while it is on screen. */
@Composable
fun <T : Any> load(name: String = "main", poll: Long = 0, fetch: suspend (Api) -> T): Loader<T> {
    val api = LocalApp.current.api!!
    @Suppress("UNCHECKED_CAST")
    val l = LocalEntry.current.cache.getOrPut(name) { Loader { fetch(api) } } as Loader<T>
    l.fetch = { fetch(api) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(l) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            l.reload()
            while (poll > 0) { delay(poll); l.reload() }
        }
    }
    return l
}

/** A long list, read page by page. [count] is how many pages were read. */
class Pages(val items: List<JSONObject>, val next: String, val extra: JSONObject, val count: Int = 1)

@Composable
fun loadPages(path: String): Loader<Pages> {
    val cache = LocalEntry.current.cache
    return load(path) { api ->
        // Reads as far as was shown before, so coming back to a long list does not lose the place.
        val have = ((cache[path] as? Loader<*>)?.data as? Pages)?.count ?: 1
        var p = page(api, path)
        while (p.count < have && p.next.isNotEmpty()) p = page(api, path, p)
        p
    }
}

/** What was changed on this page and is not saved. Lives as long as the page, also while Android recreates the activity. */
@Composable
fun changes(): androidx.compose.runtime.snapshots.SnapshotStateMap<String, String> {
    @Suppress("UNCHECKED_CAST", "UnrememberedMutableState") // remembered by the page's own cache
    return LocalEntry.current.cache.getOrPut("changes") { mutableStateMapOf<String, String>() } as androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>
}

/** Forgets what was saved, but not what was typed while saving. */
fun MutableMap<String, String>.saved(sent: Map<String, String>) = sent.forEach { (k, v) -> if (this[k] == v) remove(k) }

/** Makes leaving this page ask first while [n] changes are not saved. */
@Composable
fun Unsaved(n: Int) {
    val app = LocalApp.current
    SideEffect { app.unsaved = n }
    DisposableEffect(Unit) { onDispose { app.unsaved = 0 } }
}

suspend fun page(api: Api, path: String, after: Pages? = null): Pages {
    val cursor = after?.next.orEmpty()
    val j = api.json(path + if (cursor.isEmpty()) "" else (if ('?' in path) "&" else "?") + "cursor=" + enc(cursor))
    val p = j.o("page")
    // The list may have moved on since the page before, which would bring its last lines again.
    val all = (after?.items.orEmpty() + j.list()).distinctBy { it.s("id").ifEmpty { it.s("content_id") }.ifEmpty { it.toString() } }
    return Pages(all, if (p.b("has_more")) p.s("next_cursor") else "", j, (after?.count ?: 0) + 1)
}

@Composable
fun Page(
    title: String,
    loader: Loader<*>? = null,
    actions: @Composable RowScope.() -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottom: @Composable () -> Unit = {},
    /** Stays while the rest loads: a search field must not lose the keyboard because its results are on the way. */
    head: (LazyListScope.() -> Unit)? = null,
    hero: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var pulled by remember { mutableStateOf(false) }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = { SiloTopBar(title, bar, if (app.stack.indexOf(LocalEntry.current) > if (app.wide) 1 else 0) ({ app.back() }) else null, actions, hero) },
        bottomBar = bottom,
        containerColor = Color.Transparent,
        modifier = Modifier.imePadding(),
    ) { pad ->
        // A refresh quicker than its own animation would leave the arrow stuck on screen, so it lasts at least half a second.
        val refresh: () -> Unit = { scope.launch { pulled = true; try { coroutineScope { launch { delay(500) }; loader?.reload() } } finally { pulled = false } } }
        when {
            head == null && loader != null && loader.data == null && loader.error != null ->
                Box(Modifier.padding(pad)) { ErrorView(loader.error!!, onRetry = refresh) }
            head == null && loader != null && loader.data == null -> LoadingPage(Modifier.padding(pad))
            else -> PullablePage(pulled, refresh, LocalLayoutDirection.current.let { Modifier.padding(pad.calculateStartPadding(it), pad.calculateTopPadding(), pad.calculateEndPadding(it), 0.dp) }) {
                // Inside the pull to refresh, so that pulling down first brings the large title back.
                PageColumn(state, Modifier.nestedScroll(bar.nestedScrollConnection), pad.calculateBottomPadding()) {
                    head?.invoke(this)
                    loader?.error?.let { item(key = "error") { SettingsStatusBanner(if (loader.data == null) "Could not load" else "Could not refresh", it) } }
                    if (loader != null && loader.data == null) { if (loader.error == null) item(key = "loading") { Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { Spinner() } } }
                    else content()
                }
            }
        }
    }
}

@Composable
fun PageColumn(state: LazyListState, modifier: Modifier = Modifier, bottom: Dp = 0.dp, content: LazyListScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = maxOf(SettingsDimens.pageGutter, (maxWidth - SettingsDimens.pageMaxWidth) / 2)
        LazyColumn(
            state = state,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(side, SettingsDimens.pageTopPadding, side, SettingsDimens.pageBottomSpacer + bottom),
            verticalArrangement = Arrangement.spacedBy(SettingsDimens.sectionGap),
            content = content,
        )
    }
}

fun LazyListScope.empty(title: String, subtitle: String? = null, icon: ImageVector = Icons.Outlined.Inbox) {
    item(key = "empty") { EmptyStateView(title, subtitle, icon, Modifier.heightIn(max = 320.dp)) }
}

/** "Show more" under a list that has another page. */
fun LazyListScope.more(app: App, l: Loader<Pages>, path: String) {
    val p = l.data ?: return
    if (p.next.isEmpty()) return
    item(key = "more") {
        SettingsSectionCard {
            lan.home.foreman.ui.settings.SettingsButtonRow("Show more", { app.act { l.data = page(it, path, p) } }, labelColor = SiloAccent.Blue)
        }
    }
}

/** How far something is. It moves in waves while work is [running]; a plain level, such as a disk's, is straight. */
@Composable
fun Bar(fraction: Float, color: Color = SiloAccent.Blue, modifier: Modifier = Modifier, running: Boolean = false) = LinearWavyProgressIndicator(
    progress = { fraction.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth(), color = color, trackColor = color.copy(alpha = 0.2f),
    amplitude = if (running) WavyProgressIndicatorDefaults.indicatorAmplitude else ({ 0f }), stopSize = 0.dp,
)

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, kind: Kind = Kind.Text,
    hint: String? = null, error: Boolean = false, enabled: Boolean = true,
) = OutlinedTextField(
    value = value, onValueChange = onChange, modifier = modifier.fillMaxWidth(), enabled = enabled, isError = error,
    label = { Text(label) }, supportingText = hint?.let { { Text(it) } },
    singleLine = kind != Kind.Long, maxLines = if (kind == Kind.Long) 6 else 1,
    visualTransformation = if (kind == Kind.Password) PasswordVisualTransformation() else VisualTransformation.None,
    keyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.None, autoCorrectEnabled = kind == Kind.Long,
        keyboardType = when (kind) { Kind.Number -> KeyboardType.Decimal; Kind.Password -> KeyboardType.Password; else -> KeyboardType.Text },
    ),
    shape = MaterialTheme.shapes.medium,
    colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SiloAccent.Blue, focusedLabelColor = SiloAccent.Blue, cursorColor = SiloAccent.Blue,
    ),
)

/** The one dialog of the app: a question when it has no inputs, a form when it has. It stays open until the server agrees. */
@Composable
private fun FormDialog(app: App, f: Form) {
    val values = f.values
    var error by remember(f) { mutableStateOf<String?>(null) }
    var busy by remember(f) { mutableStateOf(false) }
    val close = { if (!busy && app.form === f) app.form = null }
    val missing = f.inputs.any { it.required && values[it.key].isNullOrBlank() }
    val send = {
        busy = true; error = null
        app.scope.launch {
            try { f.submit(values.toMap()); if (app.form === f) app.form = null }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = explain(e) } finally { busy = false }
        }
        Unit
    }
    AlertDialog(
        onDismissRequest = { if (!f.keep) close() },
        title = { Text(f.title, style = MaterialTheme.typography.headlineSmallEmphasized) },
        dismissButton = { TextButton(close, ButtonDefaults.shapes(), enabled = !busy) { Text(if (f.keep || f.button.startsWith("Cancel")) "Close" else "Cancel") } },
        confirmButton = {
            Button(send, ButtonDefaults.shapes(), enabled = !busy && !missing, colors = if (f.destructive) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors()) {
                Text(if (busy) "Working…" else f.button)
            }
        },
        text = if (f.message.isNullOrBlank() && f.inputs.isEmpty() && error == null) null else ({
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                f.message?.takeIf { it.isNotBlank() }?.let { Text(it) }
                f.inputs.forEach { x ->
                    val v = values[x.key].orEmpty()
                    when (x.kind) {
                        Kind.Toggle -> SettingsSwitchRow(x.label, v == "true", { values[x.key] = it.toString() }, description = x.hint)
                        Kind.Choice -> SettingsIndexedDropdownRow(
                            x.label, x.options.firstOrNull { it.first == v }?.second ?: v, x.options.map { it.second }, x.options.indexOfFirst { it.first == v },
                            { values[x.key] = x.options[it].first }, description = x.hint,
                        )
                        else -> Field(v, { values[x.key] = it }, x.label, kind = x.kind, hint = x.hint)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }),
    )
}

@Composable
private fun Pane(saved: SaveableStateHolder, e: Entry) = saved.SaveableStateProvider(e.id) { CompositionLocalProvider(LocalEntry provides e) { Screen(e) } }

/** A page slides in from the side it is on. The one before is gone at once: it must not run on without its place in the stack. */
@Composable
private fun Sliding(app: App, saved: SaveableStateHolder, top: Entry) {
    val before = remember { intArrayOf(0) }
    val (from, enter) = remember(top.id) {
        val was = before[0]; before[0] = app.stack.size; val turn = app.turn; app.turn = null
        (turn ?: if (app.stack.size >= was) 1 else -1) to Animatable(if (was == 0 || turn == 0) 1f else 0f)
    }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(enter) { enter.animateTo(1f, spec) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationX = (1 - enter.value) * from * 56.dp.toPx() }) { Pane(saved, top) }
}

@Composable
fun Root(app: App) {
    CompositionLocalProvider(LocalApp provides app, androidx.compose.material3.LocalContentColor provides SiloOnSurface) {
        BoxWithConstraints(Modifier.fillMaxSize().canvas()) {
            val wide = maxWidth >= 840.dp && maxHeight >= 480.dp
            SideEffect { app.wide = wide }
            val saved = rememberSaveableStateHolder()
            if (app.api == null || app.stack.isEmpty() || app.adding) {
                SignIn(app)
            } else {
                BackHandler(app.stack.size > 1) { app.back() }
                if (wide) Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(400.dp).fillMaxHeight()) { Pane(saved, app.stack[0]) }
                    VerticalDivider()
                    Box(Modifier.weight(1f).fillMaxHeight()) { Sliding(app, saved, if (app.stack.size > 1) app.stack.last() else app.side) }
                } else Sliding(app, saved, app.stack.last())
            }
            app.burst?.let { SupportConfetti(it) { app.burst = null } }
            if (app.working > 0) LinearWavyProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding().align(Alignment.TopCenter), color = SiloAccent.Blue, trackColor = Color.Transparent)
            SnackbarHost(app.snacks, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()) { Snackbar(it, shape = MaterialTheme.shapes.large) }
        }
        app.form?.let { FormDialog(app, it) }
    }
}

@Composable
fun Note(text: String) = Text(text, style = SettingsTextStyles.rowDescription, color = TheatreGlassColors.SecondaryText, modifier = Modifier.padding(horizontal = SettingsDimens.headerStartInset))

@Composable
fun Small(text: String, color: Color = SiloOnSurface) = Text(text, style = SettingsTextStyles.rowDescription, color = color)

@Composable
fun Spinner() = LoadingIndicator(Modifier.size(48.dp))
