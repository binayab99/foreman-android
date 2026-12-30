package lan.home.foreman.ui

import lan.home.foreman.tr
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import lan.home.foreman.*
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow

/** The address in use rather than the public one, so that it is plain which way the server is reached. */
fun serverLine(app: App, s: Saved) = dots(app.address(s).substringAfter("://").takeIf { it != s.name }, if (s.session == null) "Signed out" else s.user)

/** The servers a swipe goes through, in the order of the list. One that needs a sign-in is left to the menu. */
fun List<Saved>.swiped(current: String): List<Saved> = filter { it.session != null || it.id == current }

/** Names the server in use at the top of the overview, and switches to another: by a tap from a list, by a swipe to the one before or after. */
@Composable
fun ServerMenu(app: App) {
    var open by remember { mutableStateOf(false) }
    val list = app.servers.swiped(app.current); val at = list.indexOfFirst { it.id == app.current }
    var moved by remember { mutableFloatStateOf(0f) }
    val shift by animateFloatAsState(moved, label = "shift")
    val far = with(LocalDensity.current) { 32.dp.toPx() }
    val drag = rememberDraggableState { moved += it }
    Box(Modifier.padding(end = 12.dp)) {
        Row(
            Modifier.graphicsLayer { translationX = (shift / 2).coerceIn(-far / 2, far / 2) }.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
                .draggable(drag, Orientation.Horizontal, enabled = list.size > 1, onDragStopped = { speed ->
                    val way = if (moved < -far || speed < -1500) 1 else if (moved > far || speed > 1500) -1 else 0
                    moved = 0f
                    if (way != 0) list.getOrNull(at + way)?.let { app.swipeTo(it.id, way) }
                })
                .clickable(onClickLabel = tr("Switch server"), role = Role.DropdownList) { open = true }.heightIn(min = 40.dp).padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(asIs(app.server?.name.orEmpty()), Modifier.widthIn(max = 130.dp), style = SettingsTextStyles.rowDescription, color = SiloOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.UnfoldMore, tr("Switch server"), Modifier.size(18.dp), tint = TheatreGlassColors.SecondaryText)
        }
        SiloDropdownMenu(open, { open = false }) {
            app.servers.forEach { s -> SiloMenuItem(asIs(s.name), { open = false; if (s.id != app.current) app.switchTo(s.id) }, detail = serverLine(app, s), checked = s.id == app.current) }
            SiloMenuItem("Add a server", { open = false; app.adding = true }, showDivider = true, alignWithChoices = true)
            SiloMenuItem("Manage servers", { open = false; app.open("servers") }, alignWithChoices = true)
        }
    }
}

/** How a server is doing: the colour of its icon and a line about it. */
private class Health(val color: androidx.compose.ui.graphics.Color, val text: String)

private suspend fun health(app: App, s: Saved): Health {
    val a = app.apiFor(s.id) ?: return Health(TheatreGlassColors.SecondaryText, "Signed out")
    val x = try { look(a) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return Health(SiloAccent.Red, "Not reachable right now") }
    val failed = (x.plugins?.size ?: 0) + (x.tasks?.size ?: 0)
    return Health(if (x.restart || failed > 0) SiloAccent.Amber else SiloAccent.Mint, dots(if (x.restart) "Restart needed" else "Running", x.watching.takeIf { it > 0 }?.let { "$it watching" }, x.requests?.size?.takeIf { it > 0 }?.let { "$it to approve" },
        x.issues?.size?.takeIf { it > 0 }?.let { count(it.toLong(), "issue") }, failed.takeIf { it > 0 }?.let { "$it failed" }))
}

@Composable
fun ServersPage() {
    val app = LocalApp.current
    val l = load("health", 30_000) { _ -> coroutineScope { app.servers.map { s -> async { s.id to health(app, s) } }.awaitAll().toMap() } }
    Page("Servers", l, head = {
        item(key = "list") {
            SettingsSection(null, footer = "To switch quickly, swipe the server's card on the overview, or tap its name at the top.") {
                app.servers.forEach { s ->
                    val h = l.data?.get(s.id)
                    SettingsNavigationRow(asIs(s.name), description = serverLine(app, s) + (h?.let { if (s.session == null) "" else "\n" + it.text } ?: "\nChecking…"), value = if (s.id == app.current) "In use" else null, icon = Icons.Outlined.Dns, iconTint = h?.color ?: SiloAccent.Violet, onClick = { app.go("saved", s.id) })
                }
            }
        }
    }) {
        if (app.servers.size > 1) item(key = "first") {
            SettingsSection(null, footer = "The app stays on the server you are looking at until Android closes it.") {
                val ids = listOf("") + app.servers.map { it.id }; val names = listOf("The one used last") + app.servers.map { asIs(it.name) }
                val at = ids.indexOf(app.first).coerceAtLeast(0)
                SettingsIndexedDropdownRow("Open the app with", names[at], names, at, { app.openWith(ids[it]) })
            }
        }
        item(key = "add") { SettingsSectionCard { SettingsButtonRow("Add a server", { app.adding = true }, labelColor = SiloAccent.Blue) } }
    }
}

@Composable
fun SavedPage(id: String) {
    val here = LocalEntry.current
    val app = LocalApp.current; val s = app.servers.firstOrNull { it.id == id }
    Page(s?.name?.let(::asIs) ?: "Server") {
        if (s == null) { empty("This server was removed", null, Icons.Outlined.Dns); return@Page }
        item(key = "about") {
            SettingsSectionCard {
                SettingsNavigationRow("Name", value = asIs(s.name), onClick = {
                    app.ask("Rename", listOf(Input("v", "Name", s.label, hint = "Only on this phone. Empty shows the address.")), "Save") { _, v -> app.rename(id, v["v"].orEmpty()) }
                })
                SettingsRow("Account", value = if (s.session == null) "Signed out" else s.user)
                if (s.addresses.private.isNotEmpty()) SettingsRow("Private address", description = s.addresses.private)
                if (s.addresses.public.isNotEmpty()) SettingsRow("Public address", description = s.addresses.public)
                if (id == app.current) SettingsNavigationRow("Connection", description = "Change the addresses", onClick = { app.go("connection") })
            }
        }
        if (id != app.current) item(key = "switch") {
            SettingsSectionCard { SettingsButtonRow(if (s.session == null) "Sign in" else "Switch to this server", { app.switchTo(id) }, labelColor = SiloAccent.Blue) }
        }
        item(key = "remove") {
            SettingsSectionCard {
                SettingsButtonRow("Remove from this phone", {
                    app.confirm("Remove ${s.name}?", "Its addresses and sign-in are deleted from this phone. Nothing changes on the server itself.", "Remove") {
                        // The page goes first, so that it is not seen empty.
                        if (id != app.current) app.close(here)
                        app.remove(id)
                    }
                })
            }
        }
    }
}
