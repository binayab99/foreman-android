package lan.home.foreman.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import lan.home.foreman.*
import lan.home.foreman.R
import lan.home.foreman.ui.components.*
import lan.home.foreman.ui.settings.*
import lan.home.foreman.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SignIn(app: App) = key(app.adding, app.current) { SignInForm(app, if (app.adding) null else app.server) }

/** For [last], a server on the list that is signed out, or for a new one. */
@Composable
private fun SignInForm(app: App, last: Saved?) {
    var server by rememberSaveable { mutableStateOf(last?.addresses?.let { it.private.ifEmpty { it.public } }?.takeIf { it != DEMO_SERVER }.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(last?.label.orEmpty()) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var user by rememberSaveable { mutableStateOf(last?.user.orEmpty()) }
    var secret by remember { mutableStateOf("") } // Never saved with the screen's state.
    var error by remember { mutableStateOf(if (app.adding) null else app.notice) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val demo = { app.signIn(demoSession(), DEMO_SERVER, "demo", "Demo server") }
    val asDemo = mode == 0 && opensDemo(server, user, secret)
    val go: () -> Unit = {
        if (asDemo) demo() else if (!busy) {
            busy = true; error = null
            scope.launch {
                try { val (session, identity) = connect(server, app.servers, mode == 1, user.trim(), secret); app.signIn(session, session.server, identity, label) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    error = when {
                        e !is ApiError || !e.ours -> explain(e)
                        e.code == 401 -> if (mode == 1) "The server does not accept this API key." else "Wrong username or password."
                        e.code == 403 && mode == 1 -> "This API key has no administrator access."
                        else -> explain(e)
                    }
                }
                finally { busy = false }
            }
        }
    }
    val cancel = { if (!busy) app.adding = false }
    if (app.adding) BackHandler { cancel() }
    AuthStage {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.ic_fg), null, Modifier.size(132.dp))
                Text(if (app.adding) "Add a server" else "Foreman", style = SettingsTextStyles.largeTitle, color = MaterialTheme.colorScheme.onSurface)
                Text("Admin for Silo servers. Sign in with an administrator account.", style = SettingsTextStyles.rowDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (app.servers.none { it.addresses.has(DEMO_SERVER) && it.session != null }) FilledTonalButton(demo, ButtonDefaults.shapes(), Modifier.fillMaxWidth(), enabled = !busy) { Text("Try the demo") }
                Spacer(Modifier.height(4.dp))
                SettingsChoices(listOf("Password", "API key"), mode, !busy) { mode = it; secret = ""; error = null }
                SiloTextField(server, { server = it }, "Server address", keyboardType = KeyboardType.Uri)
                SiloTextField(label, { label = it }, "Name (optional)")
                if (mode == 0) SiloTextField(user, { user = it }, "Username or email", keyboardType = KeyboardType.Email)
                SiloTextField(secret, { secret = it }, if (mode == 0) "Password" else "API key", isSecure = true, imeAction = ImeAction.Go, onImeAction = go)
                error?.let {
                    val spot = remember { BringIntoViewRequester() }
                    LaunchedEffect(it) { withFrameNanos {}; spot.bringIntoView() } // It may appear behind the keyboard.
                    AuthErrorBanner(it, Modifier.bringIntoViewRequester(spot))
                }
                SiloButton("Sign in", go, Modifier.fillMaxWidth(), isLoading = busy, enabled = asDemo || server.isNotBlank() && secret.isNotEmpty() && (mode == 1 || user.isNotBlank()))
                if (app.adding) TextButton(cancel, ButtonDefaults.shapes(), enabled = !busy) { Text("Cancel") }
                val known = runCatching { app.servers.known(cleanServer(server), "") }.getOrNull()
                if (known?.addresses?.both == true) Text("If this address does not answer, the other one of ${known.name} is used.", style = SettingsTextStyles.rowDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (runCatching { cleanServer(server) }.getOrDefault("").startsWith("http://"))
                    Text("Without https:// the password travels unencrypted. Use this only on your own network or through a VPN.", style = SettingsTextStyles.rowDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                val others = if (app.adding) emptyList() else app.servers.filter { it.id != last?.id }
                if (others.isNotEmpty()) SettingsSection("Your other servers") {
                    others.forEach { s -> SettingsNavigationRow(s.name, description = serverLine(app, s), icon = Icons.Outlined.Dns, enabled = !busy, onClick = { app.switchTo(s.id) }) }
                }
            }
        }
    }
}

/** Signs in and makes sure the account may administer the server before anything is kept. Also returns what the server calls itself. */
private suspend fun connect(typed: String, servers: List<Saved>, byKey: Boolean, user: String, secret: String): Pair<Session, String> {
    val wanted = cleanServer(typed)
    val known = servers.known(wanted, "")?.addresses?.takeIf { it.both }
    var server = wanted
    // Whoever answers at the typed address is meant. Only when nobody does, a server that is known there is tried at its other address.
    val identity = try { identityAt(wanted) } catch (e: Unreached) {
        if (known == null) throw e
        server = Links(known.copy(use = Use.Auto)).address(); known.identity
    } catch (e: ApiError) { "" }
    return signInAt(server, byKey, user, secret) to identity
}

private suspend fun signInAt(server: String, byKey: Boolean, user: String, secret: String): Session {
    if (byKey) {
        val key = secret.trim()
        Api.raw(server, "GET", "/admin/server/status", token = key)
        val me = runCatching { Api.raw(server, "GET", "/account/me", token = key).json }.getOrDefault(JSONObject())
        return Session(server, key, "", me.s("username").ifEmpty { "API key" })
    }
    val r = Api.raw(server, "POST", "/auth/login", obj("username" to user, "password" to secret)).json
    val access = r.s("access_token")
    if (access.isEmpty()) throw ApiError(0, "The server did not finish the sign-in. Sign in once in the web interface first.")
    if (r.o("user").s("role") != "admin") {
        runCatching { Api.raw(server, "POST", "/auth/logout", token = access) }
        throw ApiError(0, "This account is not an administrator.")
    }
    return Session(server, access, r.s("refresh_token"), r.o("user").s("username"))
}
