package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import lan.home.foreman.*
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow

/** The address in use rather than the public one, so that it is plain which way the server is reached. */
fun serverLine(app: App, s: Saved) = dots(app.address(s).substringAfter("://").takeIf { it != s.name }, if (s.session == null) "Signed out" else s.user)

/** Names the server in use at the top of the overview, and switches to another. */
@Composable
fun ServerMenu(app: App) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 12.dp)) {
        Row(
            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(onClickLabel = "Switch server", role = Role.DropdownList) { open = true }.heightIn(min = 40.dp).padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(app.server?.name.orEmpty(), Modifier.widthIn(max = 130.dp), style = SettingsTextStyles.rowDescription, color = SiloOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.UnfoldMore, "Switch server", Modifier.size(18.dp), tint = TheatreGlassColors.SecondaryText)
        }
        SiloDropdownMenu(open, { open = false }) {
            app.servers.forEach { s -> SiloMenuItem(s.name, { open = false; if (s.id != app.current) app.switchTo(s.id) }, detail = serverLine(app, s), checked = s.id == app.current) }
            SiloMenuItem("Add a server", { open = false; app.adding = true }, showDivider = true, alignWithChoices = true)
            SiloMenuItem("Manage servers", { open = false; app.go("servers") }, alignWithChoices = true)
        }
    }
}

@Composable
fun ServersPage() {
    val app = LocalApp.current
    Page("Servers") {
        item(key = "list") {
            SettingsSection(null, footer = "To switch quickly, tap the server's name at the top of the overview.") {
                app.servers.forEach { s ->
                    SettingsNavigationRow(s.name, description = serverLine(app, s), value = if (s.id == app.current) "In use" else null, icon = Icons.Outlined.Dns, iconTint = SiloAccent.Violet, onClick = { app.go("saved", s.id) })
                }
            }
        }
        if (app.servers.size > 1) item(key = "first") {
            SettingsSection(null, footer = "The app stays on the server you are looking at until Android closes it.") {
                val ids = listOf("") + app.servers.map { it.id }; val names = listOf("The one used last") + app.servers.map { it.name }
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
    Page(s?.name ?: "Server") {
        if (s == null) { empty("This server was removed", null, Icons.Outlined.Dns); return@Page }
        item(key = "about") {
            SettingsSectionCard {
                SettingsNavigationRow("Name", value = s.name, onClick = {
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
