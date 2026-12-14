package sk.ambihue.controller
​import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.InputType
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
​class MainActivity : AppCompatActivity() {
​private lateinit var prefs: SharedPreferences
private lateinit var webView: WebView
private lateinit var statusSubtitle: TextView
private lateinit var scanStatusText: TextView
private lateinit var progressBar: LinearProgressIndicator
private lateinit var discoverBtn: MaterialButton
private lateinit var settingsCard: MaterialCardView
private lateinit var errorOverlay: ScrollView
private lateinit var errUrlInfo: TextView
private lateinit var ipEditText: TextInputEditText
​private var savedUrl: String = ""
private var isScanning: Boolean = false
​// Farebná paleta Material 3 Expressive
private val colorBg = Color.parseColor("#0D131E")
private val colorSurface = Color.parseColor("#131B29")
private val colorSurfaceHigh = Color.parseColor("#1C2638")
private val colorPrimary = Color.parseColor("#B388FF")
private val colorOnPrimary = Color.parseColor("#1E004D")
private val colorSecondaryContainer = Color.parseColor("#233047")
private val colorTertiary = Color.parseColor("#34D399")
private val colorTextPrimary = Color.parseColor("#F1F5F9")
private val colorTextSecondary = Color.parseColor("#94A3B8")
private val colorOutline = Color.parseColor("#3B4A66")
​@SuppressLint("SetJavaScriptEnabled")
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
enableEdgeToEdge()
​prefs = getSharedPreferences("ambihue_prefs", Context.MODE_PRIVATE)
savedUrl = prefs.getString("tv_url", "") ?: ""
​// Hlavný kontajner obrazovky
val rootLayout = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
setBackgroundColor(colorBg)
layoutParams = ViewGroup.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.MATCH_PARENT
)
}
​// Horná Material 3 Expressive lišta so zaoblenými spodnými rohmi
val topBar = LinearLayout(this).apply {
orientation = LinearLayout.HORIZONTAL
gravity = Gravity.CENTER_VERTICAL
setPadding(dp(16), dp(12), dp(16), dp(14))
background = GradientDrawable().apply {
setColor(colorSurface)
cornerRadii = floatArrayOf(
0f, 0f,
0f, 0f,
dp(28).toFloat(), dp(28).toFloat(),
dp(28).toFloat(), dp(28).toFloat()
)
}
elevation = dp(6).toFloat()
}
​// Neónový kruhový odznak AmbiHue
val badgeView = ImageView(this).apply {
layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
setPadding(dp(9), dp(9), dp(9), dp(9))
setImageResource(android.R.drawable.ic_menu_view)
imageTintList = ColorStateList.valueOf(Color.WHITE)
background = GradientDrawable(
GradientDrawable.Orientation.TL_BR,
intArrayOf(
Color.parseColor("#C026D3"),
Color.parseColor("#0EA5E9"),
Color.parseColor("#10B981")
)
).apply {
shape = GradientDrawable.OVAL
}
}
topBar.addView(badgeView)
​// Názov aplikácie a stav pripojenia
val titleCol = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
marginStart = dp(12)
}
}
​val titleText = TextView(this).apply {
text = "AmbiHue Sync"
setTextColor(colorTextPrimary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
setTypeface(null, Typeface.BOLD)
}
titleCol.addView(titleText)
​statusSubtitle = TextView(this).apply {
text = if (savedUrl.isNotEmpty()) savedUrl.removePrefix("http://") else "Nepripojené"
setTextColor(if (savedUrl.isNotEmpty()) colorTertiary else colorTextSecondary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
maxLines = 1
}
titleCol.addView(statusSubtitle)
topBar.addView(titleCol)
​// Rýchle tlačidlo Skenovať QR kód v hornej lište
val qrTopBtn = createCircleActionButton(android.R.drawable.ic_menu_camera) {
startQrScan()
}
topBar.addView(qrTopBtn)
​// Tlačidlo Obnoviť
val refreshBtn = createCircleActionButton(android.R.drawable.ic_popup_sync) {
errorOverlay.visibility = View.GONE
if (savedUrl.isNotEmpty()) {
webView.visibility = View.VISIBLE
webView.loadUrl(savedUrl)
} else {
settingsCard.visibility = View.VISIBLE
}
}.apply {
(layoutParams as LinearLayout.LayoutParams).marginStart = dp(8)
}
topBar.addView(refreshBtn)
​// Tlačidlo Nastavenia TV
val settingsBtn = createCircleActionButton(android.R.drawable.ic_menu_manage) {
settingsCard.visibility = if (settingsCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
}.apply {
(layoutParams as LinearLayout.LayoutParams).marginStart = dp(8)
}
topBar.addView(settingsBtn)
​rootLayout.addView(topBar)
​// Ošetrenie horných okrajov (status bar)
ViewCompat.setOnApplyWindowInsetsListener(topBar) { view, insets ->
val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
view.setPadding(dp(16), bars.top + dp(10), dp(16), dp(14))
insets
}
​// Karta pripojenia k Philips TV (Material 3 Expressive)
settingsCard = MaterialCardView(this).apply {
radius = dp(28).toFloat()
setCardBackgroundColor(colorSurfaceHigh)
cardElevation = dp(4).toFloat()
strokeWidth = dp(1)
strokeColor = Color.parseColor("#2A3750")
visibility = if (savedUrl.isEmpty()) View.VISIBLE else View.GONE
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
setMargins(dp(16), dp(14), dp(16), dp(8))
}
}
​val cardContent = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
setPadding(dp(20), dp(20), dp(20), dp(20))
}
​val cardHeading = TextView(this).apply {
text = "Pripojenie k Philips TV"
setTextColor(colorTextPrimary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
setTypeface(null, Typeface.BOLD)
}
cardContent.addView(cardHeading)
​scanStatusText = TextView(this).apply {
text = "Naskenuj QR kód z obrazovky TV alebo vyhľadaj TV v Wi-Fi."
setTextColor(colorTextSecondary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
topMargin = dp(6)
}
}
cardContent.addView(scanStatusText)
​progressBar = LinearProgressIndicator(this).apply {
isIndeterminate = true
trackCornerRadius = dp(6)
trackThickness = dp(8)
setIndicatorColor(colorPrimary, Color.parseColor("#38BDF8"), colorTertiary)
trackColor = Color.parseColor("#2A3750")
visibility = View.GONE
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
topMargin = dp(14)
}
}
cardContent.addView(progressBar)
​// Primárne tlačidlo: Skenovať QR kód z TV
val scanQrCardBtn = MaterialButton(this).apply {
text = "Naskenovať QR kód z TV"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(colorPrimary)
setTextColor(colorOnPrimary)
setTypeface(null, Typeface.BOLD)
setIconResource(android.R.drawable.ic_menu_camera)
iconTint = ColorStateList.valueOf(colorOnPrimary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(54)
).apply {
topMargin = dp(14)
}
setOnClickListener { startQrScan() }
}
cardContent.addView(scanQrCardBtn)
​// Sekundárne tlačidlo: Automaticky nájsť TV v Wi-Fi
discoverBtn = MaterialButton(this).apply {
text = "Automaticky nájsť TV v Wi-Fi"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(colorSecondaryContainer)
setTextColor(colorTextPrimary)
setTypeface(null, Typeface.BOLD)
setIconResource(android.R.drawable.ic_menu_search)
iconTint = ColorStateList.valueOf(colorTextPrimary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(52)
).apply {
topMargin = dp(10)
}
setOnClickListener { startAutoDiscovery() }
}
cardContent.addView(discoverBtn)
​val textInputLayout = TextInputLayout(this).apply {
hint = "IP adresa a port TV (napr. 192.168.1.50:8080)"
boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
setBoxCornerRadii(dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat(), dp(20).toFloat())
boxStrokeColor = colorPrimary
defaultHintTextColor = ColorStateList.valueOf(colorTextSecondary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
topMargin = dp(14)
}
}
​ipEditText = TextInputEditText(textInputLayout.context).apply {
setText(savedUrl.removePrefix("http://"))
setTextColor(colorTextPrimary)
inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
maxLines = 1
}
textInputLayout.addView(ipEditText)
cardContent.addView(textInputLayout)
​val saveBtn = MaterialButton(this).apply {
text = "Uložiť a pripojiť"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(colorSecondaryContainer)
setTextColor(colorTextPrimary)
setTypeface(null, Typeface.BOLD)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(50)
).apply {
topMargin = dp(12)
}
setOnClickListener {
val raw = ipEditText.text?.toString()?.trim() ?: ""
if (raw.isNotEmpty()) {
applyAndConnectUrl(raw)
}
}
}
cardContent.addView(saveBtn)
settingsCard.addView(cardContent)
rootLayout.addView(settingsCard)
​// Hlavný kontajner pre ovládacie rozhranie (WebView)
val webContainer = FrameLayout(this).apply {
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
0,
1f
).apply {
setMargins(dp(8), dp(6), dp(8), 0)
}
}
​webView = WebView(this).apply {
layoutParams = FrameLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.MATCH_PARENT
)
setBackgroundColor(colorBg)
visibility = if (savedUrl.isNotEmpty()) View.VISIBLE else View.GONE
settings.javaScriptEnabled = true
settings.domStorageEnabled = true
settings.cacheMode = WebSettings.LOAD_DEFAULT
settings.useWideViewPort = true
settings.loadWithOverviewMode = true
webChromeClient = WebChromeClient()
webViewClient = object : WebViewClient() {
override fun onReceivedError(
view: WebView?,
request: WebResourceRequest?,
error: WebResourceError?
) {
if (request?.isForMainFrame == true) {
showUnavailableOverlay()
}
}
​override fun onPageFinished(view: WebView?, url: String?) {
super.onPageFinished(view, url)
if (errorOverlay.visibility != View.VISIBLE) {
statusSubtitle.setTextColor(colorTertiary)
}
}
}
}
webContainer.addView(webView)
​// Obrazovka pri nedostupnom TV s možnosťou opätovne naskenovať QR kód
errorOverlay = ScrollView(this).apply {
isFillViewport = true
setBackgroundColor(colorSurface)
visibility = View.GONE
layoutParams = FrameLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.MATCH_PARENT
)
}
​val errInner = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
gravity = Gravity.CENTER
setPadding(dp(24), dp(24), dp(24), dp(24))
layoutParams = ViewGroup.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
)
}
​val errIconBadge = ImageView(this).apply {
layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
bottomMargin = dp(16)
}
setPadding(dp(16), dp(16), dp(16), dp(16))
setImageResource(android.R.drawable.ic_dialog_alert)
imageTintList = ColorStateList.valueOf(colorPrimary)
background = GradientDrawable().apply {
shape = GradientDrawable.OVAL
setColor(colorSecondaryContainer)
}
}
errInner.addView(errIconBadge)
​val errTitle = TextView(this).apply {
text = "Televízor momentálne neodpovedá"
setTextColor(colorTextPrimary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
setTypeface(null, Typeface.BOLD)
gravity = Gravity.CENTER
}
errInner.addView(errTitle)
​val errDesc = TextView(this).apply {
text = "Skontroluj, či je Philips TV zapnutý a beží na ňom AmbiHue Sync, alebo naskenuj nový QR kód z obrazovky TV."
setTextColor(colorTextSecondary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
gravity = Gravity.CENTER
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
topMargin = dp(8)
}
}
errInner.addView(errDesc)
​errUrlInfo = TextView(this).apply {
text = if (savedUrl.isNotEmpty()) "Uložená adresa: ${savedUrl.removePrefix("http://")}" else ""
setTextColor(colorTextSecondary)
setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
gravity = Gravity.CENTER
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
).apply {
topMargin = dp(6)
}
}
errInner.addView(errUrlInfo)
​// Hlavné tlačidlo pri nedostupnosti TV: Opätovne naskenovať QR kód
val rescanQrBtn = MaterialButton(this).apply {
text = "Naskenovať QR kód z TV"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(colorPrimary)
setTextColor(colorOnPrimary)
setTypeface(null, Typeface.BOLD)
setIconResource(android.R.drawable.ic_menu_camera)
iconTint = ColorStateList.valueOf(colorOnPrimary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(56)
).apply {
topMargin = dp(22)
}
setOnClickListener { startQrScan() }
}
errInner.addView(rescanQrBtn)
​// Druhé tlačidlo: Automaticky nájsť TV v Wi-Fi
val rediscoverBtn = MaterialButton(this).apply {
text = "Automaticky nájsť TV v Wi-Fi"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(colorSecondaryContainer)
setTextColor(colorTextPrimary)
setTypeface(null, Typeface.BOLD)
setIconResource(android.R.drawable.ic_menu_search)
iconTint = ColorStateList.valueOf(colorTextPrimary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(52)
).apply {
topMargin = dp(10)
}
setOnClickListener {
errorOverlay.visibility = View.GONE
settingsCard.visibility = View.VISIBLE
startAutoDiscovery()
}
}
errInner.addView(rediscoverBtn)
​// Tretie tlačidlo: Skúsiť znova načítať aktuálnu adresu
val retryBtn = MaterialButton(this).apply {
text = "Skúsiť znova"
isAllCaps = false
cornerRadius = dp(28)
strokeWidth = dp(1)
strokeColor = ColorStateList.valueOf(colorOutline)
backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
setTextColor(colorTextPrimary)
setTypeface(null, Typeface.BOLD)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
dp(50)
).apply {
topMargin = dp(10)
}
setOnClickListener {
errorOverlay.visibility = View.GONE
if (savedUrl.isNotEmpty()) {
webView.visibility = View.VISIBLE
webView.loadUrl(savedUrl)
} else {
settingsCard.visibility = View.VISIBLE
}
}
}
errInner.addView(retryBtn)
​// Štvrté tlačidlo: Zadať IP adresu ručne
val manualIpBtn = MaterialButton(this).apply {
text = "Zadať IP adresu ručne"
isAllCaps = false
cornerRadius = dp(28)
backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
setTextColor(colorPrimary)
layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.WRAP_CONTENT,
dp(46)
).apply {
topMargin = dp(6)
}
setOnClickListener {
errorOverlay.visibility = View.GONE
settingsCard.visibility = View.VISIBLE
}
}
errInner.addView(manualIpBtn)
​errorOverlay.addView(errInner)
webContainer.addView(errorOverlay)
​rootLayout.addView(webContainer)
setContentView(rootLayout)
​// Podpora systémového tlačidla Späť
onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
override fun handleOnBackPressed() {
if (webView.canGoBack()) {
webView.goBack()
} else {
isEnabled = false
onBackPressedDispatcher.onBackPressed()
}
}
})
​// Automatické pripojenie pri štarte
if (savedUrl.isNotEmpty()) {
webView.loadUrl(savedUrl)
} else {
startAutoDiscovery()
}
}
​private fun showUnavailableOverlay() {
errUrlInfo.text = if (savedUrl.isNotEmpty()) "Uložená adresa: ${savedUrl.removePrefix("http://")}" else ""
errorOverlay.visibility = View.VISIBLE
statusSubtitle.setTextColor(colorTextSecondary)
}
​private fun startQrScan() {
val options = GmsBarcodeScannerOptions.Builder()
.setBarcodeFormats(Barcode.FORMAT_QR_CODE)
.enableAutoZoom()
.build()
​val scanner = GmsBarcodeScanning.getClient(this, options)
scanner.startScan()
.addOnSuccessListener { barcode ->
val raw = barcode.rawValue?.trim() ?: ""
if (raw.isNotEmpty()) {
applyAndConnectUrl(raw)
} else {
Toast.makeText(this, "QR kód neobsahuje platnú adresu.", Toast.LENGTH_SHORT).show()
}
}
.addOnFailureListener {
Toast.makeText(
this,
"QR skener nie je momentálne dostupný. Použi vyhľadanie v Wi-Fi alebo zadaj IP adresu.",
Toast.LENGTH_LONG
).show()
errorOverlay.visibility = View.GONE
settingsCard.visibility = View.VISIBLE
}
}
​private fun applyAndConnectUrl(rawInput: String) {
val normalizedUrl = when {
rawInput.startsWith("http://", ignoreCase = true) ||
rawInput.startsWith("https://", ignoreCase = true) -> rawInput
else -> "http://$rawInput"
}
val displayHost = normalizedUrl
.removePrefix("http://")
.removePrefix("https://")
​savedUrl = normalizedUrl
prefs.edit().putString("tv_url", normalizedUrl).apply()
​ipEditText.setText(displayHost)
statusSubtitle.text = displayHost
statusSubtitle.setTextColor(colorTertiary)
scanStatusText.text = "Pripojené k: $displayHost"
​errorOverlay.visibility = View.GONE
settingsCard.visibility = View.GONE
webView.visibility = View.VISIBLE
webView.loadUrl(normalizedUrl)
}
​private fun createCircleActionButton(iconRes: Int, onClick: () -> Unit): ImageButton {
return ImageButton(this).apply {
layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
setImageResource(iconRes)
imageTintList = ColorStateList.valueOf(colorTextPrimary)
background = GradientDrawable().apply {
shape = GradientDrawable.OVAL
setColor(colorSecondaryContainer)
}
setOnClickListener { onClick() }
}
}
​private fun startAutoDiscovery() {
if (isScanning) return
lifecycleScope.launch {
isScanning = true
discoverBtn.isEnabled = false
progressBar.visibility = View.VISIBLE
errorOverlay.visibility = View.GONE
scanStatusText.text = "Hľadám Philips TV v domácej Wi-Fi sieti..."
​val foundUrl = discoverAmbiHueServer()
​isScanning = false
discoverBtn.isEnabled = true
progressBar.visibility = View.GONE
​if (foundUrl != null) {
applyAndConnectUrl(foundUrl)
} else {
scanStatusText.text = "TV sa nepodarilo nájsť automaticky. Naskenuj QR kód z TV alebo zadaj IP adresu."
settingsCard.visibility = View.VISIBLE
}
}
}
​private suspend fun discoverAmbiHueServer(): String? = withContext(Dispatchers.IO) {
val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
@Suppress("DEPRECATION")
val ipInt = wifiManager?.connectionInfo?.ipAddress ?: return@withContext null
if (ipInt == 0) return@withContext null
​@Suppress("DEPRECATION")
val deviceIp = Formatter.formatIpAddress(ipInt)
val prefix = deviceIp.substringBeforeLast(".")
val candidatePorts = listOf(8080, 8888, 8000, 3000, 5000, 8765, 8090, 80, 8081, 9000, 9090)
​val jobs = (1..254).map { host ->
async {
val targetIp = "$prefix.$host"
if (targetIp == deviceIp) return@async null
for (port in candidatePorts) {
try {
Socket().use { socket ->
socket.connect(InetSocketAddress(targetIp, port), 140)
}
val urlStr = "http://$targetIp:$port"
val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
connectTimeout = 250
readTimeout = 250
requestMethod = "GET"
}
val body = conn.inputStream.bufferedReader().use { it.readText() }.lowercase()
if (body.contains("ambihue") || body.contains("ambilight") || body.contains("hue")) {
return@async urlStr
}
} catch (_: Exception) {
}
}
null
}
}
​jobs.awaitAll().firstOrNull { it != null }
}
​private fun dp(value: Int): Int {
return TypedValue.applyDimension(
TypedValue.COMPLEX_UNIT_DIP,
value.toFloat(),
resources.displayMetrics
).toInt()
}
}
