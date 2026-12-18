package com.timesheet.app

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.timesheet.app.ui.theme.TimeSheetTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Intent?>(null)
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); incoming = intent; Reminders.channel(this); setContent { TimeSheetTheme { BayApp(incoming) { incoming = null } } } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming = intent }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BayApp(incoming: Intent?, consume: () -> Unit) {
    val context = LocalContext.current
    var auctions by remember { mutableStateOf(Store.all(context).sortedBy { it.end }) }
    var selected by remember { mutableStateOf<Auction?>(null) }
    var adding by remember { mutableStateOf(false) }
    var shared by remember { mutableStateOf("") }
    var exact by remember { mutableStateOf(Reminders.canExact(context)) }
    var notifications by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val owner = LocalLifecycleOwner.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifications = NotificationManagerCompat.from(context).areNotificationsEnabled() }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) {
            exact = Reminders.canExact(context); notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
            if (exact) Store.all(context).forEach { Reminders.schedule(context, it) }
        } }
        owner.lifecycle.addObserver(observer); onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(incoming) {
        incoming?.let { intent ->
            if (intent.action == Intent.ACTION_SEND) { shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(); adding = true }
            intent.getStringExtra("open_id")?.let { id -> selected = auctions.find { it.id == id } }
            consume()
        }
    }
    fun update(items: List<Auction>) { auctions = items.sortedBy { it.end }; Store.save(context, auctions) }
    if (adding) {
        AddAuction(initial = shared, onClose = { adding = false; shared = "" }, onSave = { item ->
            update(auctions + item); Reminders.schedule(context, item); adding = false; shared = ""
            if (Build.VERSION.SDK_INT >= 33 && !notifications) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        })
    } else if (selected != null) {
        ListingScreen(selected!!, onBack = { selected = null }, onDelete = { item -> Reminders.cancel(context, item); update(auctions.filterNot { it.id == item.id }); selected = null })
    } else {
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }
        Scaffold(
            topBar = { TopAppBar(title = { Column { Text("Bay Time", fontWeight = FontWeight.Bold); Text("YOUR AUCTION COMPANION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) } }) },
            floatingActionButton = { ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add auction") }) }
        ) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(28.dp)) {
                        Column(Modifier.fillMaxWidth().padding(22.dp)) {
                            Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.height(12.dp))
                            Text("Never miss the moment.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text("Keep an eye on the auctions you love. We'll remind you before time runs out.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (!exact) item { PermissionCard("Allow precise alarms", "Precise alarms are off. Reminders cannot be scheduled until you allow them.", "Open settings") { if (Build.VERSION.SDK_INT >= 31) context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) } }
                if (!notifications) item { PermissionCard("Turn on notifications", "Allow notifications to hear your auction alerts.", "Enable") { if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) } }
                item { Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Your auctions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text("${auctions.size} SAVED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) } }
                if (auctions.isEmpty()) item { Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) { Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.BookmarkBorder, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(12.dp)); Text("Nothing on your watchlist yet", fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(6.dp)); Text("Add an eBay item link to get started.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
                items(auctions, key = { it.id }) { item -> AuctionCard(item, now, exact) { selected = item } }
            }
        }
    }
}
@Composable
fun PermissionCard(title: String, body: String, action: String, click: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.errorContainer) { Column(Modifier.fillMaxWidth().padding(16.dp)) { Text(title, fontWeight = FontWeight.Bold); Text(body, style = MaterialTheme.typography.bodySmall); TextButton(onClick = click) { Text(action) } } }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuctionCard(item: Auction, now: Long, exact: Boolean, click: () -> Unit) {
    val status = if (item.end <= now) "ENDED" else if (item.alarmTime <= now) "REMINDER TIME PASSED" else if (!exact) "PRECISE ALARM ACCESS NEEDED" else "ALARM SET · ${item.lead} MIN BEFORE"
    Card(onClick = click, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.Gavel, null, Modifier.padding(10.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }; Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("View full listing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }; Icon(Icons.Default.ChevronRight, null) }
            Spacer(Modifier.height(16.dp)); HorizontalDivider(); Spacer(Modifier.height(12.dp))
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp)); Text("Ends ${formatTime(item.end)}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAuction(initial: String, onClose: () -> Unit, onSave: (Auction) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(initial) }
    var title by remember { mutableStateOf("") }
    var end by remember { mutableStateOf<Long?>(null) }
    var lead by remember { mutableStateOf("30") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Paste a direct eBay item link, then fetch its details.") }
    val calendar = Calendar.getInstance().apply { timeInMillis = end ?: System.currentTimeMillis() }
    Scaffold(topBar = { TopAppBar(title = { Text("Add an auction") }, navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Make time for the win.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Add the listing and choose when to be reminded. Always verify the end time against eBay.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = url, onValueChange = { url = it; end = null; title = "" }, label = { Text("eBay item link") }, placeholder = { Text("https://www.ebay.com/itm/…") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedButton(onClick = {
                val valid = listingUrl(url)
                if (valid == null) message = "Use a direct HTTPS eBay item link. Open short links in your browser first."
                else { loading = true; message = "Fetching listing details…"; scope.launch {
                    val data = preview(valid); title = data.title.orEmpty(); end = data.end?.takeIf { it > System.currentTimeMillis() }; loading = false
                    message = if (end != null) "Details found. Verify the end time with eBay before saving." else "Couldn't reliably detect an end time. Enter the auction's end date and time from eBay."
                } }
            }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Fetch listing details") }
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(title, { title = it }, label = { Text("Listing title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AUCTION ENDS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(end?.let(::formatTime) ?: "Choose date and time", style = MaterialTheme.typography.titleMedium)
                    Text("Times are in your device's local time zone.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        DatePickerDialog(context, { _, year, month, day ->
                            val chosen = Calendar.getInstance().apply { timeInMillis = end ?: System.currentTimeMillis(); set(year, month, day) }
                            TimePickerDialog(context, { _, hour, minute -> chosen.set(Calendar.HOUR_OF_DAY, hour); chosen.set(Calendar.MINUTE, minute); chosen.set(Calendar.SECOND, 0); chosen.set(Calendar.MILLISECOND, 0); end = chosen.timeInMillis }, chosen.get(Calendar.HOUR_OF_DAY), chosen.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context)).show()
                        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
                    }) { Icon(Icons.Default.CalendarToday, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Set date & time") }
                }
            }
            OutlinedTextField(lead, { if (it.length <= 6 && it.all(Char::isDigit)) lead = it }, label = { Text("Remind me this many minutes before") }, supportingText = { Text("For example: 30 minutes or 120 minutes (2 hours).") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), modifier = Modifier.fillMaxWidth(), singleLine = true)
            val error = when {
                listingUrl(url) == null -> "Enter a valid eBay item link."
                title.isBlank() -> "Enter a listing title."
                end == null -> "Choose the auction end time."
                lead.toIntOrNull() == null || (lead.toIntOrNull() ?: 0) < 1 -> "Enter at least one minute."
                (end ?: 0L) - (lead.toIntOrNull() ?: 0) * 60_000L <= System.currentTimeMillis() -> "Choose an end time and lead time with a future reminder."
                else -> null
            }
            Button(onClick = { val valid = listingUrl(url); val time = end; val minutes = lead.toIntOrNull(); if (valid != null && time != null && minutes != null && error == null) onSave(Auction.new(valid, title.trim(), time, minutes)) }, enabled = error == null && !loading, modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.Alarm, null); Spacer(Modifier.width(8.dp)); Text("Save auction & set alarm") }
            if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingScreen(item: Auction, onBack: () -> Unit, onDelete: (Auction) -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Remove auction?") }, text = { Text("This also cancels its reminder.") }, confirmButton = { TextButton(onClick = { confirm = false; onDelete(item) }) { Text("Remove") } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep") } })
    Scaffold(topBar = { TopAppBar(title = { Text("Auction listing", maxLines = 1) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }, actions = { IconButton(onClick = { confirm = true }) { Icon(Icons.Default.DeleteOutline, "Remove auction") } }) }, bottomBar = {
        Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) { Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Ends ${formatTime(item.end)} · ${item.lead} min reminder", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp)); Button(onClick = {
                try { val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.url)); intent.addCategory(Intent.CATEGORY_BROWSABLE); intent.selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER); context.startActivity(intent) } catch (_: Exception) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text("Open in browser") }
        } }
    }) { padding ->
        AndroidView(modifier = Modifier.fillMaxSize().padding(padding), factory = { ctx -> WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false
            webViewClient = WebViewClient(); loadUrl(item.url)
        } }, onRelease = { it.stopLoading(); it.destroy() })
    }
}
