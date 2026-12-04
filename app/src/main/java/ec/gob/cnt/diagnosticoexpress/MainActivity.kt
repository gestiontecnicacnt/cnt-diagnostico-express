package ec.gob.cnt.diagnosticoexpress

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.card.MaterialCardView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 1001
        private const val APN_CNT = "internet.cnt.net.ec"
        private const val URL_CHATBOT_NEVA =
            "https://ia.cnt.gob.ec/widget-preview?bot=asistente-sac-eva&tenant=Contact-Center-CNT"
        private const val URL_ROBOT_PNG = "https://ia.cnt.gob.ec/assets/robot/robot.png"
        private const val URL_ARCOTEL_IMEI_PRIMARIA = "https://www.tucelularlegal.info/"
        private const val URL_ARCOTEL_HOMOLOGACION = "https://www.arcotel.gob.ec/homologacion/"
        private const val URL_POLITICA_PRIVACIDAD = "https://www.cnt.gob.ec"
        private const val PREFS_NAME = "cnt_diagnostico_prefs"
        private const val KEY_AVISO_MOSTRADO = "aviso_permiso_mostrado"
        private const val KEY_MODO_OSCURO = "modo_oscuro_activo"
        private const val KEY_IMEI_1 = "imei_guardado_slot_1"
        private const val KEY_IMEI_2 = "imei_guardado_slot_2"
        private const val ARCHIVO_ROBOT_CACHE = "robot_cnt_hd.png"
        private const val SUBTITULO_VELOCIDAD_LIMPIO = "Ping • Bajada • Subida"
    }

    private enum class TipoIcono {
        SOL, LUNA, SYNC, APN, RED, ROBOT, TELEFONO, VELOCIMETRO, ESCUDO, SIM, CHECK, ALERTA, CAMARA
    }

    private enum class EstiloBotonModal {
        PRIMARIO_AZUL, ACENTO_CIAN, VERDE_CORPORATIVO, SECUNDARIO_BORDE, NEUTRO_CERRAR
    }

    private data class AccionModal(
        val texto: String,
        val estilo: EstiloBotonModal = EstiloBotonModal.PRIMARIO_AZUL,
        val cerrarAlTocar: Boolean = true,
        val accion: (() -> Unit)? = null
    )

    private data class FilaDatoModal(
        val etiqueta: String,
        val valor: String,
        val esAlerta: Boolean = false,
        val esExito: Boolean = false
    )

    private data class InfoBandejaSim(
        val subId: Int,
        val numeroBandeja: Int,
        val esEsim: Boolean,
        val operadora: String,
        val plmn: String,
        val esCnt: Boolean,
        val tieneDatosAsignados: Boolean
    )

    private data class LecturaHardwareImei(
        val imei1Completo: String,
        val imei2Completo: String,
        val tac1: String,
        val tac2: String,
        val soportaDualSlot: Boolean
    )

    private data class FichaTecnicaEnlace(
        val esWifi: Boolean,
        val equipo: String,
        val tipoServicio: String,
        val canalBanda: String,
        val routerInicial: String,
        val ipGateway: String
    )

    private val handlerUI = Handler(Looper.getMainLooper())
    private val ejecutorRed = Executors.newCachedThreadPool()
    private var cortinaFinalizada = false
    private var modoOscuroActivo = true
    private var listaBandejasDetectadas: List<InfoBandejaSim> = emptyList()
    private var bitmapRobotCache: Bitmap? = null
    private var dialogoHomologacionActivo: Dialog? = null

    private var animPulsoHeader: ObjectAnimator? = null
    private var animPulsoAlerta: ObjectAnimator? = null

    private val selectorCapturaImei =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                procesarCapturaParaExtraerImei(uri)
            }
        }

    private lateinit var rootContainer: FrameLayout
    private lateinit var panelPrincipal: LinearLayout
    private lateinit var layoutEncabezado: LinearLayout
    private lateinit var layoutContenido: LinearLayout
    private lateinit var layoutBarraHerramientas: LinearLayout
    private lateinit var layoutCortina: LinearLayout

    private lateinit var cardLogoCortina: MaterialCardView
    private lateinit var tvTituloCortina: TextView
    private lateinit var tvSubtituloCortina: TextView
    private lateinit var cardBarraCarga: MaterialCardView
    private lateinit var viewProgresoCortina: View

    private lateinit var cardToggleTema: MaterialCardView
    private lateinit var ivIconoTema: ImageView
    private lateinit var cardTelemetriaEquipo: MaterialCardView
    private lateinit var ivIconoDispositivo: ImageView
    private lateinit var tvModeloDispositivo: TextView
    private lateinit var viewPuntoEnVivoHeader: View
    private lateinit var tvEstadoEscaneoHeader: TextView

    private lateinit var cardBtnVelocidad: MaterialCardView
    private lateinit var ivIconoVelocidad: ImageView
    private lateinit var tvTituloVelocidad: TextView
    private lateinit var tvSubVelocidad: TextView

    private lateinit var cardBtnHomologacion: MaterialCardView
    private lateinit var ivIconoHomologacion: ImageView
    private lateinit var tvTituloHomologacion: TextView
    private lateinit var tvSubHomologacion: TextView

    private lateinit var cardContenedorAlerta: MaterialCardView
    private lateinit var cardContenedorResultados: MaterialCardView
    private lateinit var cardContenedorAcciones: MaterialCardView

    private lateinit var tvTituloContenedor1: TextView
    private lateinit var tvBadgeEstadoGlobal: TextView
    private lateinit var tvDescContenedor1: TextView
    private lateinit var tvTituloContenedor2: TextView
    private lateinit var tvDescContenedor2: TextView
    private lateinit var tvTituloContenedor3: TextView
    private lateinit var tvDescContenedor3: TextView

    private lateinit var cardItemOperador: MaterialCardView
    private lateinit var cardItemSim: MaterialCardView
    private lateinit var cardItemTecnologia: MaterialCardView
    private lateinit var cardItemDatos: MaterialCardView
    private lateinit var cardItemSenal: MaterialCardView
    private lateinit var cardItemConexion: MaterialCardView

    private lateinit var tarjetasResultados: List<MaterialCardView>
    private lateinit var textosPrincipalesResultados: List<TextView>
    private lateinit var textosSecundariosResultados: List<TextView>

    private lateinit var cvCajaEstadoApn: MaterialCardView
    private lateinit var viewPulsoAlerta: View
    private lateinit var tvDiagnosticoApn: TextView

    private lateinit var tvOperador: TextView
    private lateinit var tvSubOperador: TextView
    private lateinit var tvEstadoSim: TextView
    private lateinit var tvSubSim: TextView
    private lateinit var tvTecnologiaRed: TextView
    private lateinit var tvSubTecnologia: TextView
    private lateinit var tvDatosMoviles: TextView
    private lateinit var tvSubDatos: TextView
    private lateinit var tvCalidadSenal: TextView
    private lateinit var tvSubSenal: TextView
    private lateinit var tvConexionActiva: TextView
    private lateinit var tvSubConexion: TextView

    private lateinit var cardBtnActualizar: MaterialCardView
    private lateinit var cardBtnAbrirApn: MaterialCardView
    private lateinit var cardBtnRefrescarRed: MaterialCardView
    private lateinit var cardBtnChatea: MaterialCardView

    private lateinit var ivIconoActualizar: ImageView
    private lateinit var ivIconoApn: ImageView
    private lateinit var ivIconoRed: ImageView
    private lateinit var ivIconoRobot: ImageView

    private lateinit var tvPoliticaPrivacidad: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configurarBarraEstadoInmersiva()
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        modoOscuroActivo = prefs.getBoolean(KEY_MODO_OSCURO, true)

        inicializarVistas()
        optimizarNitidezImagenes(rootContainer)
        configurarMargenesSistema()
        configurarFondosYVectorialesHD()
        cargarIconoRobotCntHD()
        cargarTelemetriaDispositivo()
        aplicarTemaVisual(animado = false)
        configurarAccionesYResortes()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })

        reproducirCortinaInicio()
    }

    override fun onResume() {
        super.onResume()
        tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO
        intentarImportarImeiDesdePortapapeles(silencioso = true)
        if (cortinaFinalizada) {
            layoutCortina.visibility = View.GONE
            ejecutarDiagnostico(animarTarjetas = false)
            iniciarPulsosEnVivo()
        }
    }

    override fun onStop() {
        super.onStop()
        detenerPulsosEnVivo()
        if (!cortinaFinalizada) {
            handlerUI.removeCallbacksAndMessages(null)
            finalizarCortinaInmediatamente()
        }
    }

    override fun onDestroy() {
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        super.onDestroy()
    }

    private fun finalizarCortinaInmediatamente() {
        layoutCortina.animate().cancel()
        layoutCortina.visibility = View.GONE
        cortinaFinalizada = true
        listOf(
            cardTelemetriaEquipo, cardContenedorAlerta,
            layoutBarraHerramientas, cardContenedorResultados, cardContenedorAcciones
        ).forEach {
            it.animate().cancel()
            it.alpha = 1f
            it.translationY = 0f
        }
    }

    private fun configurarBarraEstadoInmersiva() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
    }

    private fun configurarMargenesSistema() {
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            layoutEncabezado.setPadding(
                dpAPx(16),
                barras.top + dpAPx(10),
                dpAPx(16),
                dpAPx(26)
            )
            layoutContenido.setPadding(
                dpAPx(12),
                0,
                dpAPx(12),
                barras.bottom + dpAPx(4)
            )
            insets
        }
    }

    private fun dpAPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun optimizarNitidezImagenes(vista: View) {
        if (vista is ImageView) {
            (vista.drawable as? BitmapDrawable)?.apply {
                isFilterBitmap = true
                setAntiAlias(true)
            }
        } else if (vista is ViewGroup) {
            for (i in 0 until vista.childCount) {
                optimizarNitidezImagenes(vista.getChildAt(i))
            }
        }
    }

    private fun inicializarVistas() {
        rootContainer = findViewById(R.id.rootContainer)
        panelPrincipal = findViewById(R.id.panelPrincipal)
        layoutEncabezado = findViewById(R.id.layoutEncabezado)
        layoutContenido = findViewById(R.id.layoutContenido)
        layoutBarraHerramientas = findViewById(R.id.layoutBarraHerramientas)
        layoutCortina = findViewById(R.id.layoutCortina)

        cardLogoCortina = findViewById(R.id.cardLogoCortina)
        tvTituloCortina = findViewById(R.id.tvTituloCortina)
        tvSubtituloCortina = findViewById(R.id.tvSubtituloCortina)
        cardBarraCarga = findViewById(R.id.cardBarraCarga)
        viewProgresoCortina = findViewById(R.id.viewProgresoCortina)

        cardToggleTema = findViewById(R.id.cardToggleTema)
        ivIconoTema = findViewById(R.id.ivIconoTema)
        cardTelemetriaEquipo = findViewById(R.id.cardTelemetriaEquipo)
        ivIconoDispositivo = findViewById(R.id.ivIconoDispositivo)
        tvModeloDispositivo = findViewById(R.id.tvModeloDispositivo)
        viewPuntoEnVivoHeader = findViewById(R.id.viewPuntoEnVivoHeader)
        tvEstadoEscaneoHeader = findViewById(R.id.tvEstadoEscaneoHeader)

        cardBtnVelocidad = findViewById(R.id.cardBtnVelocidad)
        ivIconoVelocidad = findViewById(R.id.ivIconoVelocidad)
        tvTituloVelocidad = findViewById(R.id.tvTituloVelocidad)
        tvSubVelocidad = findViewById(R.id.tvSubVelocidad)

        cardBtnHomologacion = findViewById(R.id.cardBtnHomologacion)
        ivIconoHomologacion = findViewById(R.id.ivIconoHomologacion)
        tvTituloHomologacion = findViewById(R.id.tvTituloHomologacion)
        tvSubHomologacion = findViewById(R.id.tvSubHomologacion)

        cardContenedorAlerta = findViewById(R.id.cardContenedorAlerta)
        cardContenedorResultados = findViewById(R.id.cardContenedorResultados)
        cardContenedorAcciones = findViewById(R.id.cardContenedorAcciones)

        tvTituloContenedor1 = findViewById(R.id.tvTituloContenedor1)
        tvBadgeEstadoGlobal = findViewById(R.id.tvBadgeEstadoGlobal)
        tvDescContenedor1 = findViewById(R.id.tvDescContenedor1)
        tvTituloContenedor2 = findViewById(R.id.tvTituloContenedor2)
        tvDescContenedor2 = findViewById(R.id.tvDescContenedor2)
        tvTituloContenedor3 = findViewById(R.id.tvTituloContenedor3)
        tvDescContenedor3 = findViewById(R.id.tvDescContenedor3)

        cardItemOperador = findViewById(R.id.cardItemOperador)
        cardItemSim = findViewById(R.id.cardItemSim)
        cardItemTecnologia = findViewById(R.id.cardItemTecnologia)
        cardItemDatos = findViewById(R.id.cardItemDatos)
        cardItemSenal = findViewById(R.id.cardItemSenal)
        cardItemConexion = findViewById(R.id.cardItemConexion)

        cvCajaEstadoApn = findViewById(R.id.cvCajaEstadoApn)
        viewPulsoAlerta = findViewById(R.id.viewPulsoAlerta)
        tvDiagnosticoApn = findViewById(R.id.tvDiagnosticoApn)

        tvOperador = findViewById(R.id.tvOperador)
        tvSubOperador = findViewById(R.id.tvSubOperador)
        tvEstadoSim = findViewById(R.id.tvEstadoSim)
        tvSubSim = findViewById(R.id.tvSubSim)
        tvTecnologiaRed = findViewById(R.id.tvTecnologiaRed)
        tvSubTecnologia = findViewById(R.id.tvSubTecnologia)
        tvDatosMoviles = findViewById(R.id.tvDatosMoviles)
        tvSubDatos = findViewById(R.id.tvSubDatos)
        tvCalidadSenal = findViewById(R.id.tvCalidadSenal)
        tvSubSenal = findViewById(R.id.tvSubSenal)
        tvConexionActiva = findViewById(R.id.tvConexionActiva)
        tvSubConexion = findViewById(R.id.tvSubConexion)

        cardBtnActualizar = findViewById(R.id.cardBtnActualizar)
        cardBtnAbrirApn = findViewById(R.id.cardBtnAbrirApn)
        cardBtnRefrescarRed = findViewById(R.id.cardBtnRefrescarRed)
        cardBtnChatea = findViewById(R.id.cardBtnChatea)

        ivIconoActualizar = findViewById(R.id.ivIconoActualizar)
        ivIconoApn = findViewById(R.id.ivIconoApn)
        ivIconoRed = findViewById(R.id.ivIconoRed)
        ivIconoRobot = findViewById(R.id.ivIconoRobot)

        tvPoliticaPrivacidad = findViewById(R.id.tvPoliticaPrivacidad)

        tarjetasResultados = listOf(
            cardItemOperador, cardItemSim, cardItemTecnologia,
            cardItemDatos, cardItemSenal, cardItemConexion
        )

        textosPrincipalesResultados = listOf(
            tvOperador, tvEstadoSim, tvTecnologiaRed,
            tvDatosMoviles, tvCalidadSenal, tvConexionActiva
        )

        textosSecundariosResultados = listOf(
            tvSubOperador,
            tvSubSim,
            tvSubTecnologia,
            tvSubDatos,
            tvSubSenal,
            tvSubConexion
        )
    }

    private fun configurarFondosYVectorialesHD() {
        val radioCurva = dpAPx(26).toFloat()
        layoutEncabezado.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ContextCompat.getColor(this, R.color.cnt_azul_noche),
                ContextCompat.getColor(this, R.color.cnt_azul_institucional),
                ContextCompat.getColor(this, R.color.cnt_celeste_cian)
            )
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radioCurva, radioCurva, radioCurva, radioCurva)
        }

        layoutCortina.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ContextCompat.getColor(this, R.color.cnt_azul_noche),
                ContextCompat.getColor(this, R.color.cnt_azul_profundo),
                ContextCompat.getColor(this, R.color.cnt_azul_institucional)
            )
        )

        viewPuntoEnVivoHeader.background = crearCirculo(
            ContextCompat.getColor(this, R.color.cnt_verde_brillante)
        )

        ivIconoDispositivo.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.TELEFONO, Color.WHITE))
        ivIconoVelocidad.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.VELOCIMETRO, Color.WHITE))
        ivIconoHomologacion.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.ESCUDO, Color.WHITE))
        ivIconoActualizar.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.SYNC, Color.WHITE))
        ivIconoApn.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.APN, Color.WHITE))
        ivIconoRed.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.RED, Color.WHITE))
        ivIconoRobot.setImageDrawable(IconoVectorialCntDrawable(TipoIcono.ROBOT, Color.WHITE))
    }

    private fun aplicarBitmapRobotHD(iv: ImageView, bmp: Bitmap) {
        val drawableHD = BitmapDrawable(resources, bmp).apply {
            isFilterBitmap = true
            setAntiAlias(true)
        }
        iv.setPadding(dpAPx(1), dpAPx(1), dpAPx(1), dpAPx(1))
        iv.setImageDrawable(drawableHD)
    }

    private fun cargarIconoRobotCntHD() {
        val opcionesHD = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val archivoCache = File(filesDir, ARCHIVO_ROBOT_CACHE)
        if (archivoCache.exists()) {
            val bmpLocal = BitmapFactory.decodeFile(archivoCache.absolutePath, opcionesHD)
            if (bmpLocal != null) {
                bitmapRobotCache = bmpLocal
                aplicarBitmapRobotHD(ivIconoRobot, bmpLocal)
                return
            }
        }

        ejecutorRed.execute {
            try {
                val conn = (URL(URL_ROBOT_PNG).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    doInput = true
                }
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opcionesHD)
                    if (bmp != null) {
                        FileOutputStream(archivoCache).use { it.write(bytes) }
                        bitmapRobotCache = bmp
                        handlerUI.post { aplicarBitmapRobotHD(ivIconoRobot, bmp) }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun crearCirculo(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun crearCirculoDegradado(c1: Int, c2: Int): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
            shape = GradientDrawable.OVAL
        }
    }

    private fun crearPastilla(colorFondo: Int, colorBorde: Int, radioDp: Int = 12, grosorBordeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpAPx(radioDp).toFloat()
            setColor(colorFondo)
            if (grosorBordeDp > 0) {
                setStroke(dpAPx(grosorBordeDp), colorBorde)
            }
        }
    }

    private fun crearBotonDegradado(c1: Int, c2: Int, radioDp: Int = 14): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c1, c2)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpAPx(radioDp).toFloat()
        }
    }

    private fun obtenerNombreComercialEquipo(): String {
        val fabricante = Build.MANUFACTURER.orEmpty().trim()
        val modelo = Build.MODEL.orEmpty().trim()
        return when {
            modelo.startsWith(fabricante, ignoreCase = true) -> modelo
            fabricante.isNotBlank() -> "${fabricante.replaceFirstChar { it.uppercase() }} $modelo"
            else -> modelo.ifBlank { "Dispositivo Android" }
        }
    }

    private fun cargarTelemetriaDispositivo() {
        val equipo = obtenerNombreComercialEquipo()
        tvModeloDispositivo.text = "$equipo • Android ${Build.VERSION.RELEASE}"
        tvSubHomologacion.text = "${Build.MODEL.orEmpty().ifBlank { "Equipo" }} • IMEI / ARCOTEL"
        tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO
    }

    private fun aplicarTemaVisual(animado: Boolean) {
        if (animado) {
            panelPrincipal.alpha = 0.88f
            panelPrincipal.animate().alpha(1f).setDuration(240L).start()
        }

        val fondoApp = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_fondo else R.color.cnt_fondo_app
        )
        val superficie = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_superficie else R.color.cnt_blanco
        )
        val caja = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_caja else R.color.cnt_gris_caja
        )
        val borde = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val textoPrincipal = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_texto else R.color.cnt_texto_principal
        )
        val textoSecundario = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_subtexto else R.color.cnt_texto_secundario
        )
        val acentoTitulo = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_celeste_suave else R.color.cnt_azul_profundo
        )

        rootContainer.setBackgroundColor(fondoApp)
        panelPrincipal.setBackgroundColor(fondoApp)

        listOf(cardContenedorAlerta, cardContenedorResultados, cardContenedorAcciones).forEach { card ->
            card.setCardBackgroundColor(superficie)
            card.strokeColor = borde
        }

        cardBtnVelocidad.setCardBackgroundColor(superficie)
        cardBtnVelocidad.strokeColor = ContextCompat.getColor(this, R.color.cnt_celeste_cian)
        tvTituloVelocidad.setTextColor(textoPrincipal)
        tvSubVelocidad.setTextColor(
            ContextCompat.getColor(
                this, if (modoOscuroActivo) R.color.cnt_celeste_brillante else R.color.cnt_azul_institucional
            )
        )

        cardBtnHomologacion.setCardBackgroundColor(superficie)
        cardBtnHomologacion.strokeColor = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_azul_institucional else R.color.cnt_borde_tarjeta
        )
        tvTituloHomologacion.setTextColor(textoPrincipal)
        tvSubHomologacion.setTextColor(textoSecundario)

        listOf(tvTituloContenedor1, tvTituloContenedor2, tvTituloContenedor3).forEach {
            it.setTextColor(acentoTitulo)
        }
        listOf(tvDescContenedor1, tvDescContenedor2, tvDescContenedor3).forEach {
            it.setTextColor(textoSecundario)
        }

        tarjetasResultados.forEach { item ->
            item.setCardBackgroundColor(caja)
            item.strokeColor = borde
        }
        textosPrincipalesResultados.forEach { it.setTextColor(textoPrincipal) }
        textosSecundariosResultados.forEach { it.setTextColor(textoSecundario) }

        tvPoliticaPrivacidad.setTextColor(
            ContextCompat.getColor(
                this, if (modoOscuroActivo) R.color.cnt_celeste_brillante else R.color.cnt_azul_institucional
            )
        )

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = !modoOscuroActivo

        val iconoObjetivo = if (modoOscuroActivo) TipoIcono.SOL else TipoIcono.LUNA
        ivIconoTema.setImageDrawable(IconoVectorialCntDrawable(iconoObjetivo, Color.WHITE))
    }

    private fun configurarAccionesYResortes() {
        listOf(
            cardToggleTema, cardBtnVelocidad, cardBtnHomologacion,
            cardItemOperador, cardItemSim, cardItemTecnologia,
            cardItemDatos, cardItemSenal, cardItemConexion,
            cardBtnActualizar, cardBtnAbrirApn, cardBtnRefrescarRed, cardBtnChatea
        ).forEach { instalarEfectoResorte(it) }

        cardToggleTema.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            modoOscuroActivo = !modoOscuroActivo
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MODO_OSCURO, modoOscuroActivo).apply()

            ivIconoTema.animate().rotationBy(180f).setDuration(320L).start()
            aplicarTemaVisual(animado = true)
            ejecutarDiagnostico(animarTarjetas = false)
        }

        cardBtnVelocidad.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarModalVelocimetro()
        }

        cardBtnHomologacion.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarModalHomologacionArcotel()
        }

        cardItemOperador.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarDetalleBandejasSim()
        }

        cardItemSim.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarDetalleBandejasSim()
        }

        cardItemTecnologia.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            Toast.makeText(this, "Selecciona el modo de red preferido (5G / 4G / 3G)", Toast.LENGTH_SHORT).show()
            abrirAjustesSeguros(
                Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }

        cardItemDatos.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            abrirAjustesDatosMoviles()
        }

        cardItemSenal.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarDetalleCalidadSenal()
        }

        cardItemConexion.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            abrirPanelFlotanteInternet()
        }

        cardBtnActualizar.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            ivIconoActualizar.animate()
                .rotationBy(360f)
                .setDuration(550L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            iniciarFlujoDiagnostico(forzarSolicitud = true, animarTarjetas = true)
            Toast.makeText(this, "Diagnóstico actualizado en vivo", Toast.LENGTH_SHORT).show()
        }

        cardBtnAbrirApn.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarAsistenteApnCorporativo()
        }

        cardBtnRefrescarRed.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarModalRefrescarRed()
        }

        cardBtnChatea.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            abrirChatbotNevaIntegrado()
        }

        tvPoliticaPrivacidad.setOnClickListener {
            mostrarDialogoPrivacidad()
        }
    }

    private fun abrirPanelFlotanteInternet() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                Toast.makeText(
                    this,
                    "Desactiva el interruptor Wi-Fi en el panel inferior",
                    Toast.LENGTH_SHORT
                ).show()
                startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                return
            } catch (_: Exception) {
            }
        }
        abrirAjustesSeguros(
            Settings.ACTION_WIFI_SETTINGS,
            Settings.ACTION_WIRELESS_SETTINGS
        )
    }

    private fun abrirAjustesDatosMoviles() {
        try {
            startActivity(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
        } catch (_: Exception) {
            abrirPanelFlotanteInternet()
        }
    }

    private fun instalarEfectoResorte(vista: View) {
        vista.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(OvershootInterpolator(1.8f))
                        .start()
                }
            }
            false
        }
    }

    // ================= MOTOR DE VENTANAS MODALES CORPORATIVAS =================

    private fun mostrarModalCorporativo(
        insignia: String,
        titulo: String,
        subtitulo: String? = null,
        icono: TipoIcono,
        filasDatos: List<FilaDatoModal> = emptyList(),
        pasosGuia: List<String> = emptyList(),
        vistaExtra: View? = null,
        cancelable: Boolean = true,
        botones: List<AccionModal>
    ): Dialog {
        val dialogo = Dialog(this)
        dialogo.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialogo.setCancelable(cancelable)

        val esOscuro = modoOscuroActivo
        val colorSuperficie = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_superficie else R.color.cnt_blanco
        )
        val colorCaja = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_caja else R.color.cnt_gris_caja
        )
        val colorBorde = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val colorTexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_texto else R.color.cnt_texto_principal
        )
        val colorSubtexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_subtexto else R.color.cnt_texto_secundario
        )
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)
        val colorCianBrillante = ContextCompat.getColor(this, R.color.cnt_celeste_brillante)
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)
        val colorAzulProfundo = ContextCompat.getColor(this, R.color.cnt_azul_profundo)
        val colorVerde = ContextCompat.getColor(this, R.color.cnt_verde_whatsapp)

        val tarjetaRaiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpAPx(18), dpAPx(16), dpAPx(18), dpAPx(16))
            background = crearPastilla(colorSuperficie, colorBorde, radioDp = 22, grosorBordeDp = 1)
        }

        val filaEncabezado = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val circuloIcono = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpAPx(42), dpAPx(42)).apply {
                marginEnd = dpAPx(12)
            }
            background = crearCirculoDegradado(colorAzulProfundo, colorCian)
        }
        val ivIconoHeader = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(dpAPx(10), dpAPx(10), dpAPx(10), dpAPx(10))
            setImageDrawable(IconoVectorialCntDrawable(icono, Color.WHITE))
        }
        circuloIcono.addView(ivIconoHeader)

        val colTitulos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvInsignia = TextView(this).apply {
            text = insignia.uppercase(Locale.getDefault())
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.07f
            setTextColor(if (esOscuro) colorCianBrillante else colorAzul)
        }
        val tvTit = TextView(this).apply {
            text = titulo
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTexto)
        }
        colTitulos.addView(tvInsignia)
        colTitulos.addView(tvTit)

        filaEncabezado.addView(circuloIcono)
        filaEncabezado.addView(colTitulos)

        if (cancelable) {
            val btnEquis = TextView(this).apply {
                text = "✕"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorSubtexto)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dpAPx(32), dpAPx(32)).apply {
                    marginStart = dpAPx(6)
                }
                background = crearPastilla(colorCaja, colorBorde, radioDp = 16)
                setOnClickListener { dialogo.dismiss() }
            }
            instalarEfectoResorte(btnEquis)
            filaEncabezado.addView(btnEquis)
        }

        tarjetaRaiz.addView(filaEncabezado)

        val scrollInterno = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(10) }
        }
        val cuerpoModal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        if (!subtitulo.isNullOrBlank()) {
            val tvSub = TextView(this).apply {
                text = subtitulo
                textSize = 12f
                setTextColor(colorSubtexto)
                setLineSpacing(0f, 1.18f)
                setPadding(0, 0, 0, dpAPx(8))
            }
            cuerpoModal.addView(tvSub)
        }

        filasDatos.forEach { fila ->
            val fondoTarjeta = when {
                fila.esAlerta -> ContextCompat.getColor(this, R.color.cnt_rojo_pastel)
                fila.esExito -> ContextCompat.getColor(this, R.color.cnt_verde_suave)
                else -> colorCaja
            }
            val bordeTarjeta = when {
                fila.esAlerta -> ContextCompat.getColor(this, R.color.cnt_rojo_borde)
                fila.esExito -> ContextCompat.getColor(this, R.color.cnt_verde_borde)
                else -> colorBorde
            }
            val colorEtiqueta = when {
                fila.esAlerta -> ContextCompat.getColor(this, R.color.cnt_rojo_texto)
                fila.esExito -> ContextCompat.getColor(this, R.color.cnt_verde_texto)
                esOscuro -> colorCianBrillante
                else -> colorAzul
            }
            val colorVal = when {
                fila.esAlerta -> ContextCompat.getColor(this, R.color.cnt_rojo_texto)
                fila.esExito -> ContextCompat.getColor(this, R.color.cnt_verde_texto)
                else -> colorTexto
            }

            val itemCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpAPx(12), dpAPx(8), dpAPx(12), dpAPx(8))
                background = crearPastilla(fondoTarjeta, bordeTarjeta, radioDp = 12)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpAPx(6) }
            }
            val tvLbl = TextView(this).apply {
                text = fila.etiqueta.uppercase(Locale.getDefault())
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorEtiqueta)
            }
            val tvVal = TextView(this).apply {
                text = fila.valor
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorVal)
                setPadding(0, dpAPx(2), 0, 0)
            }
            itemCard.addView(tvLbl)
            itemCard.addView(tvVal)
            cuerpoModal.addView(itemCard)
        }

        if (pasosGuia.isNotEmpty()) {
            val cajaPasos = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpAPx(12), dpAPx(10), dpAPx(12), dpAPx(10))
                background = crearPastilla(colorCaja, colorBorde, radioDp = 13)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpAPx(2); bottomMargin = dpAPx(6) }
            }
            pasosGuia.forEachIndexed { idx, textoPaso ->
                val filaPaso = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx < pasosGuia.lastIndex) bottomMargin = dpAPx(7) }
                }
                val tvNum = TextView(this).apply {
                    text = "${idx + 1}"
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dpAPx(20), dpAPx(20)).apply {
                        marginEnd = dpAPx(9)
                        topMargin = dpAPx(1)
                    }
                    background = crearCirculo(colorCian)
                }
                val tvPaso = TextView(this).apply {
                    text = textoPaso
                    textSize = 11.5f
                    setTextColor(colorTexto)
                    setLineSpacing(0f, 1.15f)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                filaPaso.addView(tvNum)
                filaPaso.addView(tvPaso)
                cajaPasos.addView(filaPaso)
            }
            cuerpoModal.addView(cajaPasos)
        }

        if (vistaExtra != null) {
            cuerpoModal.addView(vistaExtra)
        }

        scrollInterno.addView(cuerpoModal)
        tarjetaRaiz.addView(scrollInterno)

        val colBotones = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(10) }
        }

        botones.forEachIndexed { idx, cfg ->
            val btn = TextView(this).apply {
                text = cfg.texto
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = dpAPx(43)
                setPadding(dpAPx(14), dpAPx(10), dpAPx(14), dpAPx(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < botones.lastIndex) bottomMargin = dpAPx(7) }

                when (cfg.estilo) {
                    EstiloBotonModal.PRIMARIO_AZUL -> {
                        setTextColor(Color.WHITE)
                        background = crearBotonDegradado(colorAzulProfundo, colorAzul, radioDp = 14)
                    }
                    EstiloBotonModal.ACENTO_CIAN -> {
                        setTextColor(Color.WHITE)
                        background = crearBotonDegradado(colorAzul, colorCian, radioDp = 14)
                    }
                    EstiloBotonModal.VERDE_CORPORATIVO -> {
                        setTextColor(Color.WHITE)
                        background = crearPastilla(colorVerde, colorVerde, radioDp = 14, grosorBordeDp = 0)
                    }
                    EstiloBotonModal.SECUNDARIO_BORDE -> {
                        setTextColor(if (esOscuro) colorCianBrillante else colorAzul)
                        background = crearPastilla(colorCaja, colorCian, radioDp = 14, grosorBordeDp = 1)
                    }
                    EstiloBotonModal.NEUTRO_CERRAR -> {
                        setTextColor(colorSubtexto)
                        background = crearPastilla(colorCaja, colorBorde, radioDp = 14, grosorBordeDp = 1)
                    }
                }

                setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    if (cfg.cerrarAlTocar) {
                        dialogo.dismiss()
                    }
                    cfg.accion?.invoke()
                }
            }
            instalarEfectoResorte(btn)
            colBotones.addView(btn)
        }

        tarjetaRaiz.addView(colBotones)
        dialogo.setContentView(tarjetaRaiz)

        dialogo.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.68f)
            clearFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            )
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        tarjetaRaiz.scaleX = 0.91f
        tarjetaRaiz.scaleY = 0.91f
        tarjetaRaiz.alpha = 0f
        dialogo.show()
        tarjetaRaiz.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()

        return dialogo
    }

    // ================= CORTINA Y CASCADA INICIAL =================

    private fun reproducirCortinaInicio() {
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        cortinaFinalizada = false

        listOf(
            cardTelemetriaEquipo, cardContenedorAlerta,
            layoutBarraHerramientas, cardContenedorResultados, cardContenedorAcciones
        ).forEach {
            it.alpha = 0f
            it.translationY = dpAPx(16).toFloat()
        }

        layoutCortina.visibility = View.VISIBLE
        layoutCortina.alpha = 1f
        layoutCortina.translationY = 0f

        cardLogoCortina.alpha = 0f
        cardLogoCortina.scaleX = 0.80f
        cardLogoCortina.scaleY = 0.80f
        tvTituloCortina.alpha = 0f
        tvSubtituloCortina.alpha = 0f
        cardBarraCarga.alpha = 0f
        viewProgresoCortina.scaleX = 0f

        cardLogoCortina.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(700L)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        tvTituloCortina.animate().alpha(1f).setStartDelay(180L).setDuration(500L).start()
        tvSubtituloCortina.animate().alpha(1f).setStartDelay(260L).setDuration(500L).start()

        cardBarraCarga.animate()
            .alpha(1f)
            .setStartDelay(300L)
            .setDuration(300L)
            .withStartAction {
                viewProgresoCortina.pivotX = 0f
                viewProgresoCortina.animate()
                    .scaleX(1f)
                    .setDuration(1250L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()

        handlerUI.postDelayed({
            val desplazamiento = if (layoutCortina.height > 0) -layoutCortina.height.toFloat() else -1500f
            layoutCortina.animate()
                .translationY(desplazamiento)
                .alpha(0f)
                .setDuration(460L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    layoutCortina.visibility = View.GONE
                    cortinaFinalizada = true
                    animarEntradaCascada()
                    iniciarPulsosEnVivo()
                    iniciarFlujoDiagnostico(forzarSolicitud = false, animarTarjetas = false)
                }
                .start()
        }, 1650L)
    }

    private fun animarEntradaCascada() {
        val bloques = listOf(
            cardTelemetriaEquipo,
            cardContenedorAlerta,
            layoutBarraHerramientas,
            cardContenedorResultados,
            cardContenedorAcciones
        )
        bloques.forEachIndexed { indice, vista ->
            vista.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(indice * 55L)
                .setDuration(300L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun iniciarPulsosEnVivo() {
        detenerPulsosEnVivo()

        animPulsoHeader = ObjectAnimator.ofPropertyValuesHolder(
            viewPuntoEnVivoHeader,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.3f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.25f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.25f, 1f)
        ).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        animPulsoAlerta = ObjectAnimator.ofPropertyValuesHolder(
            viewPulsoAlerta,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.25f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.25f, 1f)
        ).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun detenerPulsosEnVivo() {
        animPulsoHeader?.cancel()
        animPulsoHeader = null
        animPulsoAlerta?.cancel()
        animPulsoAlerta = null
    }

    private fun iniciarFlujoDiagnostico(forzarSolicitud: Boolean, animarTarjetas: Boolean) {
        val tienePermiso = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (tienePermiso) {
            ejecutarDiagnostico(animarTarjetas = animarTarjetas)
            return
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val avisoYaMostrado = prefs.getBoolean(KEY_AVISO_MOSTRADO, false)

        if (!avisoYaMostrado || forzarSolicitud) {
            mostrarModalCorporativo(
                insignia = "CNT EP • DIAGNÓSTICO SEGURO",
                titulo = "Lectura de Bandejas SIM y Red",
                subtitulo = "Autoriza el acceso de solo lectura para identificar tus líneas activas, código TAC y tecnología de red:",
                icono = TipoIcono.SIM,
                cancelable = false,
                filasDatos = listOf(
                    FilaDatoModal("Bandejas y eSIM", "Identifica Bandeja 1, Bandeja 2 y perfiles eSIM"),
                    FilaDatoModal("Estado de Red y TAC", "Detecta tecnología 5G / 4G LTE / 3G y código TAC del equipo"),
                    FilaDatoModal("Privacidad Garantizada", "No accede a llamadas, contactos ni ubicación", esExito = true)
                ),
                botones = listOf(
                    AccionModal("Permitir Lectura de Red", EstiloBotonModal.ACENTO_CIAN) {
                        prefs.edit().putBoolean(KEY_AVISO_MOSTRADO, true).apply()
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.READ_PHONE_STATE),
                            REQUEST_PERMISSIONS_CODE
                        )
                    },
                    AccionModal("Continuar sin permiso", EstiloBotonModal.NEUTRO_CERRAR) {
                        prefs.edit().putBoolean(KEY_AVISO_MOSTRADO, true).apply()
                        ejecutarDiagnostico(animarTarjetas = animarTarjetas)
                    }
                )
            )
        } else {
            ejecutarDiagnostico(animarTarjetas = animarTarjetas)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS_CODE) {
            ejecutarDiagnostico(animarTarjetas = true)
        }
    }

    // ================= DIAGNÓSTICO EN TIEMPO REAL + DUAL SIM / eSIM =================

    private fun leerBandejasSimActivas(tmDefault: TelephonyManager): List<InfoBandejaSim> {
        val tienePermiso = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!tienePermiso) return emptyList()

        return try {
            val subManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            val dataSubId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                SubscriptionManager.getDefaultDataSubscriptionId()
            } else {
                -1
            }

            val subs = subManager.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }
            subs.map { info ->
                val bandeja = if (info.simSlotIndex >= 0) info.simSlotIndex + 1 else 1
                val esEsim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.isEmbedded else false
                val carrier = info.carrierName?.toString().orEmpty()
                    .ifBlank { info.displayName?.toString().orEmpty() }
                    .ifBlank { tmDefault.networkOperatorName.orEmpty() }
                    .ifBlank { "Operadora" }
                val plmn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "${info.mccString.orEmpty()}${info.mncString.orEmpty()}"
                } else {
                    @Suppress("DEPRECATION")
                    if (info.mcc > 0) "${info.mcc}${info.mnc.toString().padStart(2, '0')}" else ""
                }
                val esCnt = plmn == "74002" || carrier.contains("CNT", ignoreCase = true)
                val esDatos = dataSubId != -1 && info.subscriptionId == dataSubId

                InfoBandejaSim(
                    subId = info.subscriptionId,
                    numeroBandeja = bandeja,
                    esEsim = esEsim,
                    operadora = carrier.trim(),
                    plmn = plmn,
                    esCnt = esCnt,
                    tieneDatosAsignados = esDatos
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun ejecutarDiagnostico(animarTarjetas: Boolean) {
        val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        val horaActual = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        tvEstadoEscaneoHeader.text = "EN VIVO • $horaActual"
        tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO

        listaBandejasDetectadas = leerBandejasSimActivas(telephonyManager)

        val nombreOperadorBase = telephonyManager.networkOperatorName.orEmpty().ifBlank { "No detectado" }
        val codigoOperadorBase = telephonyManager.simOperator.orEmpty()
            .ifBlank { telephonyManager.networkOperator.orEmpty() }
        val simListaBase = telephonyManager.simState == TelephonyManager.SIM_STATE_READY

        val chipCnt: InfoBandejaSim? = listaBandejasDetectadas.firstOrNull { it.esCnt }
        val chipDatos: InfoBandejaSim? = listaBandejasDetectadas.firstOrNull { it.tieneDatosAsignados }
            ?: listaBandejasDetectadas.firstOrNull()

        val hayAlgunChipCnt: Boolean
        val datosEnOtraOperadora: Boolean

        if (listaBandejasDetectadas.isNotEmpty()) {
            hayAlgunChipCnt = chipCnt != null
            datosEnOtraOperadora = hayAlgunChipCnt && chipDatos != null && !chipDatos.esCnt

            if (listaBandejasDetectadas.size >= 2) {
                val b1 = listaBandejasDetectadas[0]
                val b2 = listaBandejasDetectadas[1]
                val tag1 = if (b1.esEsim) "eSIM" else "B${b1.numeroBandeja}"
                val tag2 = if (b2.esEsim) "eSIM" else "B${b2.numeroBandeja}"
                tvOperador.text = "$tag1: ${acortarOperadora(b1.operadora)} • $tag2: ${acortarOperadora(b2.operadora)}"
                tvSubOperador.text = "Dual activo • Toca para detalle"

                val etiquetaDatos = chipDatos?.let {
                    if (it.esEsim) "Datos: eSIM (${acortarOperadora(it.operadora)})"
                    else "Datos: B${it.numeroBandeja} (${acortarOperadora(it.operadora)})"
                } ?: "2 líneas detectadas"

                val tieneEsim = listaBandejasDetectadas.any { it.esEsim }
                tvEstadoSim.text = if (tieneEsim) "SIM + eSIM Activas" else "2 SIMs Activas"
                tvSubSim.text = etiquetaDatos
            } else {
                val unico = listaBandejasDetectadas[0]
                val prefijo = if (unico.esEsim) "eSIM" else "B${unico.numeroBandeja}"
                val sufijoPlmn = if (unico.plmn.isNotBlank()) " (${unico.plmn})" else ""
                tvOperador.text = "$prefijo: ${unico.operadora}$sufijoPlmn"
                tvSubOperador.text = if (unico.esEsim) "Perfil digital eSIM (Toca +)" else "Bandeja ${unico.numeroBandeja} activa (Toca +)"

                tvEstadoSim.text = if (unico.esEsim) "eSIM Activa / Lista" else "SIM Física Lista"
                tvSubSim.text = "Bandeja ${unico.numeroBandeja} operativa"
            }
        } else {
            hayAlgunChipCnt = codigoOperadorBase == "74002" || nombreOperadorBase.contains("CNT", ignoreCase = true)
            datosEnOtraOperadora = false

            tvOperador.text = if (codigoOperadorBase.isNotBlank()) {
                "$nombreOperadorBase ($codigoOperadorBase)"
            } else {
                nombreOperadorBase
            }
            tvSubOperador.text = "Red móvil registrada"

            tvEstadoSim.text = when (telephonyManager.simState) {
                TelephonyManager.SIM_STATE_READY -> "Activa / Lista"
                TelephonyManager.SIM_STATE_ABSENT -> "Sin chip SIM / eSIM"
                TelephonyManager.SIM_STATE_PIN_REQUIRED -> "Requiere PIN"
                TelephonyManager.SIM_STATE_PUK_REQUIRED -> "Requiere PUK"
                TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Bloqueada"
                else -> "No disponible"
            }
            tvSubSim.text = "Disponibilidad del chip"
        }

        val tmParaLectura = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && chipDatos != null) {
            telephonyManager.createForSubscriptionId(chipDatos.subId)
        } else {
            telephonyManager
        }

        val tecnologia = obtenerTecnologiaRed(tmParaLectura)
        tvTecnologiaRed.text = tecnologia
        tvSubTecnologia.text = "5G / 4G LTE • Toca cambiar"

        val redActiva = connectivityManager.activeNetwork
        val capacidades = connectivityManager.getNetworkCapabilities(redActiva)
        val wifiActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val celularActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val internetCelularValidado = celularActivo &&
            capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val datosActivos = obtenerEstadoDatosMoviles(tmParaLectura, celularActivo)
        tvDatosMoviles.text = if (datosActivos) "Activados" else "Desactivados"
        tvSubDatos.text = when {
            !datosActivos -> "Apagados • Toca activar"
            datosEnOtraOperadora && chipDatos != null -> "En ${acortarOperadora(chipDatos.operadora)} • Toca cambiar"
            chipDatos != null && chipDatos.esEsim -> "eSIM CNT • Toca ajustar"
            chipDatos != null -> "Bandeja ${chipDatos.numeroBandeja} • Toca ajustar"
            else -> "Interruptor • Toca ajustar"
        }

        val senal = obtenerCalidadSenal(tmParaLectura)
        tvCalidadSenal.text = senal
        tvSubSenal.text = "Cobertura • Toca ver detalle"

        tvConexionActiva.text = when {
            wifiActivo -> "Wi-Fi"
            celularActivo -> "Datos Móviles"
            else -> "Sin conexión"
        }
        tvSubConexion.text = when {
            wifiActivo -> "Toca para apagar Wi-Fi"
            celularActivo -> "Red móvil • Toca panel"
            else -> "Sin red • Toca activar"
        }

        val bordeNormal = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val bordeAlerta = ContextCompat.getColor(this, R.color.cnt_rojo_borde)
        val simEfectivaLista = simListaBase || listaBandejasDetectadas.isNotEmpty()

        cardItemOperador.strokeColor = if (hayAlgunChipCnt) bordeNormal else bordeAlerta
        cardItemSim.strokeColor = if (simEfectivaLista && !datosEnOtraOperadora) bordeNormal else bordeAlerta
        cardItemTecnologia.strokeColor = if (tecnologia.contains("Sin") || tecnologia.contains("Requiere")) bordeAlerta else bordeNormal
        cardItemDatos.strokeColor = if (datosActivos && !datosEnOtraOperadora) bordeNormal else bordeAlerta
        cardItemSenal.strokeColor = if (senal.startsWith("Sin")) bordeAlerta else bordeNormal
        cardItemConexion.strokeColor = if (!wifiActivo && !celularActivo) bordeAlerta else bordeNormal

        when {
            !simEfectivaLista -> actualizarCajaAlerta(
                mensaje = "Falta SIM / eSIM: No se detecta tarjeta SIM ni perfil eSIM activo en las bandejas.",
                etiqueta = "REVISAR SIM",
                esAlertaRojoPastel = true
            )
            !hayAlgunChipCnt -> actualizarCajaAlerta(
                mensaje = "Sin línea CNT detectada: Las bandejas activas no registran red CNT EP (74002).",
                etiqueta = "OTRA RED",
                esAlertaRojoPastel = true
            )
            datosEnOtraOperadora && chipCnt != null && chipDatos != null -> {
                val ubicacionCnt = if (chipCnt.esEsim) "eSIM" else "Bandeja ${chipCnt.numeroBandeja}"
                actualizarCajaAlerta(
                    mensaje = "Datos en otra SIM: CNT está en $ubicacionCnt, pero los datos usan ${chipDatos.operadora}. Cambia la SIM de datos.",
                    etiqueta = "CAMBIAR SIM DATOS",
                    esAlertaRojoPastel = true
                )
            }
            !datosActivos -> actualizarCajaAlerta(
                mensaje = "Datos Móviles apagados: Toca 'Datos Móviles' o enciéndelos para validar salida en red CNT.",
                etiqueta = "DATOS APAGADOS",
                esAlertaRojoPastel = true
            )
            wifiActivo -> actualizarCajaAlerta(
                mensaje = "Prueba pendiente: Toca 'Conexión Activa' para apagar el Wi-Fi y validar el APN $APN_CNT.",
                etiqueta = "APAGAR WI-FI",
                esAlertaRojoPastel = true
            )
            internetCelularValidado -> {
                val tipoLinea = if (chipCnt?.esEsim == true) "eSIM" else "SIM"
                actualizarCajaAlerta(
                    mensaje = "Configuración operativa: $tipoLinea CNT conectada correctamente con APN $APN_CNT.",
                    etiqueta = "OPERATIVO",
                    esAlertaRojoPastel = false
                )
            }
            else -> actualizarCajaAlerta(
                mensaje = "Falta configurar APN: Datos encendidos sin Internet. Toca 'Configurar APN / eSIM' para aplicar $APN_CNT.",
                etiqueta = "REVISAR APN",
                esAlertaRojoPastel = true
            )
        }

        if (animarTarjetas) {
            tarjetasResultados.forEachIndexed { i, card ->
                card.alpha = 0.55f
                card.scaleX = 0.96f
                card.scaleY = 0.96f
                card.animate()
                    .alpha(1f).scaleX(1f).scaleY(1f)
                    .setStartDelay(i * 35L)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun acortarOperadora(nombre: String): String {
        return when {
            nombre.contains("CNT", ignoreCase = true) -> "CNT"
            nombre.length > 10 -> nombre.take(10).trim()
            else -> nombre
        }
    }

    // ================= MODALES CORPORATIVOS DE SEÑAL, BANDEJAS, APN Y RED =================

    private fun mostrarDetalleCalidadSenal() {
        val tmBase = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val chipDatos = listaBandejasDetectadas.firstOrNull { it.tieneDatosAsignados }
            ?: listaBandejasDetectadas.firstOrNull()
        val tmLectura = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && chipDatos != null) {
            tmBase.createForSubscriptionId(chipDatos.subId)
        } else {
            tmBase
        }

        val nivelTexto = tvCalidadSenal.text.toString()
        var nivelNum = -1
        var detalleDbm = ""

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val ss = tmLectura.signalStrength
                nivelNum = ss?.level ?: -1
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ss != null) {
                    val celda = ss.cellSignalStrengths.firstOrNull()
                    if (celda != null && celda.dbm in -145..-30) {
                        detalleDbm = "${celda.dbm} dBm (ASU ${celda.asuLevel})"
                    }
                }
            } catch (_: Throwable) {
            }
        }

        val esBuena = nivelNum >= 3
        val esBaja = nivelNum in 0..1 || nivelTexto.startsWith("Sin")

        val filas = mutableListOf<FilaDatoModal>()
        filas.add(
            FilaDatoModal(
                etiqueta = "Intensidad de Cobertura",
                valor = if (detalleDbm.isNotEmpty()) "$nivelTexto • $detalleDbm" else nivelTexto,
                esExito = esBuena,
                esAlerta = esBaja
            )
        )
        filas.add(
            FilaDatoModal(
                etiqueta = "Red y Tecnología Activa",
                valor = "${tvOperador.text} • ${tvTecnologiaRed.text}"
            )
        )
        filas.add(
            FilaDatoModal(
                etiqueta = "Recomendación Técnica",
                valor = when {
                    esBuena -> "Recepción óptima con la radiobase CNT. No requiere ajustes de antena."
                    esBaja -> "Señal débil en esta ubicación. Prueba 'Refrescar Antena (Modo Avión)' o acércate a una zona despejada."
                    else -> "Cobertura funcional para voz y datos. Si notas intermitencia, refresca el registro en la antena."
                },
                esAlerta = esBaja
            )
        )

        mostrarModalCorporativo(
            insignia = "TELEMETRÍA DE RADIO • CNT EP",
            titulo = "Detalle de Calidad de Señal",
            icono = TipoIcono.RED,
            filasDatos = filas,
            botones = listOf(
                AccionModal("Refrescar Antena (Modo Avión)", EstiloBotonModal.ACENTO_CIAN) {
                    mostrarModalRefrescarRed()
                },
                AccionModal("Entendido", EstiloBotonModal.NEUTRO_CERRAR)
            )
        )
    }

    private fun mostrarDetalleBandejasSim() {
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val ranurasTotales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) tm.phoneCount else 1
        val filas = mutableListOf<FilaDatoModal>()

        filas.add(FilaDatoModal("Capacidad del Equipo", "$ranurasTotales ranura(s) telefónicas soportadas"))

        if (listaBandejasDetectadas.isEmpty()) {
            filas.add(FilaDatoModal("Línea Detectada", "${tvOperador.text} • ${tvEstadoSim.text}"))
            filas.add(
                FilaDatoModal(
                    "Sugerencia",
                    "Toca 'Actualizar Diagnóstico' y concede permiso telefónico para desglosar Bandeja 1, Bandeja 2 y eSIM.",
                    esAlerta = true
                )
            )
        } else {
            listaBandejasDetectadas.forEach { b ->
                val formatoChip = if (b.esEsim) "Perfil Digital eSIM" else "SIM Física"
                val rol = if (b.tieneDatosAsignados) "Línea activa de Datos Móviles" else "Línea de Voz y SMS"
                val plmnTxt = if (b.plmn.isNotBlank()) "PLMN ${b.plmn}" else "Red activa"
                filas.add(
                    FilaDatoModal(
                        etiqueta = "Bandeja ${b.numeroBandeja} • $formatoChip",
                        valor = "${b.operadora} ($plmnTxt)\n$rol",
                        esExito = b.esCnt && b.tieneDatosAsignados,
                        esAlerta = !b.esCnt && b.tieneDatosAsignados
                    )
                )
            }
            if (ranurasTotales >= 2 && listaBandejasDetectadas.size == 1) {
                val libre = if (listaBandejasDetectadas[0].numeroBandeja == 1) 2 else 1
                filas.add(FilaDatoModal("Bandeja $libre", "Ranura libre o desactivada"))
            }
        }

        mostrarModalCorporativo(
            insignia = "CNT EP • LECTURA MULTI-SIM",
            titulo = "Detalle de Bandejas SIM y eSIM",
            icono = TipoIcono.SIM,
            filasDatos = filas,
            botones = listOf(
                AccionModal("Abrir Ajustes de Tarjetas SIM", EstiloBotonModal.ACENTO_CIAN) {
                    abrirAjustesSeguros(Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
                },
                AccionModal("Entendido", EstiloBotonModal.NEUTRO_CERRAR)
            )
        )
    }

    private fun mostrarAsistenteApnCorporativo() {
        copiarTextoPortapapeles("APN CNT", APN_CNT, mostrarToast = false)
        val chipCnt = listaBandejasDetectadas.firstOrNull { it.esCnt }
        val ubicacion = when {
            chipCnt == null -> "Tu línea CNT (SIM física o perfil eSIM)"
            chipCnt.esEsim -> "Perfil eSIM CNT (Bandeja ${chipCnt.numeroBandeja})"
            else -> "Bandeja ${chipCnt.numeroBandeja} • ${chipCnt.operadora}"
        }

        mostrarModalCorporativo(
            insignia = "CONFIGURACIÓN ASISTIDA • SIM / eSIM",
            titulo = "Configurar Punto de Acceso CNT",
            subtitulo = "Ya copiamos el APN oficial en tu portapapeles para que solo tengas que pegarlo:",
            icono = TipoIcono.APN,
            filasDatos = listOf(
                FilaDatoModal("APN Copiado Automáticamente ✓", APN_CNT, esExito = true),
                FilaDatoModal("Línea donde aplicar", ubicacion)
            ),
            pasosGuia = listOf(
                "Toca el botón inferior 'Ir a Ajustes de APN' y verifica estar en tu línea CNT.",
                "Presiona el ícono (+) o 'Nuevo APN' en la parte superior.",
                "En 'Nombre' escribe CNT EP y en 'APN' mantén presionado y selecciona Pegar ($APN_CNT).",
                "Toca el menú (⋮) → Guardar y deja marcado el círculo junto a CNT EP."
            ),
            botones = listOf(
                AccionModal("Ir a Ajustes de APN", EstiloBotonModal.PRIMARIO_AZUL) {
                    abrirAjustesApnConSubId(chipCnt?.subId)
                },
                AccionModal("Copiar APN nuevamente", EstiloBotonModal.SECUNDARIO_BORDE, cerrarAlTocar = false) {
                    copiarTextoPortapapeles("APN CNT", APN_CNT, mostrarToast = true)
                },
                AccionModal("Cerrar", EstiloBotonModal.NEUTRO_CERRAR)
            )
        )
    }

    private fun abrirAjustesApnConSubId(subId: Int?) {
        try {
            val intent = Intent(Settings.ACTION_APN_SETTINGS).apply {
                if (subId != null && subId != -1) {
                    putExtra("sub_id", subId)
                }
            }
            startActivity(intent)
        } catch (_: Exception) {
            abrirAjustesSeguros(Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        }
    }

    private fun mostrarModalRefrescarRed() {
        mostrarModalCorporativo(
            insignia = "OPTIMIZACIÓN DE SEÑAL • CNT EP",
            titulo = "Refrescar Red y Modo Móvil",
            subtitulo = "Reinicia el registro de tu antena o selecciona la tecnología preferida sin apagar el equipo:",
            icono = TipoIcono.RED,
            filasDatos = listOf(
                FilaDatoModal(
                    "Refrescar Antena (Modo Avión)",
                    "Activa Modo Avión durante 10 segundos y apágalo para renovar tu IP y registro en radiobase CNT."
                ),
                FilaDatoModal(
                    "Selector 5G / 4G LTE / 3G",
                    "Abre la configuración de modo de red preferido y selección automática de operador."
                )
            ),
            botones = listOf(
                AccionModal("Abrir Modo Avión (Refrescar Red)", EstiloBotonModal.ACENTO_CIAN) {
                    Toast.makeText(this, "Activa Modo Avión 10 segundos y desactívalo", Toast.LENGTH_LONG).show()
                    abrirAjustesSeguros(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
                },
                AccionModal("Cambiar Modo 5G / 4G / 3G", EstiloBotonModal.PRIMARIO_AZUL) {
                    abrirAjustesSeguros(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, Settings.ACTION_DATA_ROAMING_SETTINGS)
                },
                AccionModal("Cerrar", EstiloBotonModal.NEUTRO_CERRAR)
            )
        )
    }

    // ================= CAJITA VISUAL IMEI 1/2 + AUTO-LLENADO PORTAL ARCOTEL =================

    private fun validarImeiLuhnGsma(imei: String): Boolean {
        if (imei.length != 15 || !imei.all { it.isDigit() } || imei == "000000000000000") return false
        var suma = 0
        for (i in 0 until 15) {
            var digito = imei[i].digitToInt()
            if (i % 2 == 1) {
                digito *= 2
                if (digito > 9) digito -= 9
            }
            suma += digito
        }
        return suma % 10 == 0
    }

    private fun leerHardwareImeiYTac(): LecturaHardwareImei {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var imei1 = prefs.getString(KEY_IMEI_1, "").orEmpty()
        var imei2 = prefs.getString(KEY_IMEI_2, "").orEmpty()
        var tac1 = ""
        var tac2 = ""

        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val ranuras = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) tm.phoneCount.coerceAtLeast(1) else 1
        val soportaDual = ranuras >= 2 || listaBandejasDetectadas.size >= 2 || imei2.isNotEmpty()

        val tienePermiso = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (tienePermiso) {
            if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.P) {
                try {
                    val hw1 = tm.getImei(0).orEmpty()
                    if (validarImeiLuhnGsma(hw1)) imei1 = hw1
                    val hw2 = tm.getImei(1).orEmpty()
                    if (validarImeiLuhnGsma(hw2) && hw2 != imei1) imei2 = hw2
                } catch (_: Throwable) {
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val t0 = tm.getTypeAllocationCode(0).orEmpty().filter { it.isDigit() }
                    if (t0.length == 8) tac1 = t0
                } catch (_: Throwable) {
                }
                if (tac1.isEmpty()) {
                    try {
                        val tDefault = tm.typeAllocationCode.orEmpty().filter { it.isDigit() }
                        if (tDefault.length == 8) tac1 = tDefault
                    } catch (_: Throwable) {
                    }
                }
                try {
                    val t1 = tm.getTypeAllocationCode(1).orEmpty().filter { it.isDigit() }
                    if (t1.length == 8) tac2 = t1
                } catch (_: Throwable) {
                }
                if (tac2.isEmpty() && listaBandejasDetectadas.size >= 2) {
                    try {
                        val sub2 = listaBandejasDetectadas[1].subId
                        val tSub2 = tm.createForSubscriptionId(sub2).typeAllocationCode.orEmpty().filter { it.isDigit() }
                        if (tSub2.length == 8) tac2 = tSub2
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        if (tac1.isEmpty() && imei1.length == 15) tac1 = imei1.take(8)
        if (tac2.isEmpty() && imei2.length == 15) tac2 = imei2.take(8)

        return LecturaHardwareImei(
            imei1Completo = imei1,
            imei2Completo = imei2,
            tac1 = tac1,
            tac2 = tac2,
            soportaDualSlot = soportaDual
        )
    }

    private fun guardarImeisDetectados(nuevosImeis: List<String>, tac1: String, tac2: String) {
        val validos = nuevosImeis.filter { validarImeiLuhnGsma(it) }.distinct()
        if (validos.isEmpty()) return

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var actual1 = prefs.getString(KEY_IMEI_1, "").orEmpty()
        var actual2 = prefs.getString(KEY_IMEI_2, "").orEmpty()

        if (validos.size >= 2) {
            if (tac1.length == 8 && tac2.length == 8 && tac1 != tac2) {
                actual1 = validos.firstOrNull { it.startsWith(tac1) } ?: validos[0]
                actual2 = validos.firstOrNull { it.startsWith(tac2) && it != actual1 }
                    ?: validos.firstOrNull { it != actual1 }.orEmpty()
            } else {
                actual1 = validos[0]
                actual2 = validos[1]
            }
        } else {
            val unico = validos[0]
            if (tac2.length == 8 && tac1 != tac2 && unico.startsWith(tac2)) {
                actual2 = unico
            } else if (actual1.isEmpty() || actual1 == unico) {
                actual1 = unico
            } else if (actual2.isEmpty() || actual2 == unico) {
                actual2 = unico
            } else {
                actual1 = unico
            }
        }

        prefs.edit()
            .putString(KEY_IMEI_1, actual1)
            .putString(KEY_IMEI_2, actual2)
            .apply()
    }

    private fun intentarImportarImeiDesdePortapapeles(silencioso: Boolean): Boolean {
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val textoClip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            val candidatos = Regex("\\b\\d{15}\\b")
                .findAll(textoClip.replace(" ", "").replace("-", ""))
                .map { it.value }
                .filter { validarImeiLuhnGsma(it) }
                .distinct()
                .toList()

            if (candidatos.isNotEmpty()) {
                val hw = leerHardwareImeiYTac()
                val yaEstaba = candidatos.all { it == hw.imei1Completo || it == hw.imei2Completo }
                if (!yaEstaba) {
                    guardarImeisDetectados(candidatos, hw.tac1, hw.tac2)
                    if (!silencioso) {
                        Toast.makeText(this, "IMEI importado del portapapeles", Toast.LENGTH_SHORT).show()
                    }
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun procesarCapturaParaExtraerImei(uriCaptura: Uri) {
        val dialogoProcesando = mostrarModalCorporativo(
            insignia = "MOTOR ÓPTICO LOCAL • CNT EP",
            titulo = "Analizando Captura de Pantalla",
            subtitulo = "Extrayendo y verificando los 15 dígitos de IMEI 1 e IMEI 2 sin subir imágenes a Internet...",
            icono = TipoIcono.CAMARA,
            cancelable = false,
            vistaExtra = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                setPadding(0, dpAPx(8), 0, dpAPx(8))
                addView(ProgressBar(this@MainActivity))
            },
            botones = emptyList()
        )

        try {
            val imagen = InputImage.fromFilePath(this, uriCaptura)
            val reconocedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            reconocedor.process(imagen)
                .addOnSuccessListener { visionText: Text ->
                    dialogoProcesando.dismiss()
                    val encontrados = extraerImeisDesdeOcr(visionText)
                    if (encontrados.isNotEmpty()) {
                        val hw = leerHardwareImeiYTac()
                        guardarImeisDetectados(encontrados, hw.tac1, hw.tac2)
                        dialogoHomologacionActivo?.dismiss()
                        Toast.makeText(
                            this,
                            "¡Listo! Se extrajeron ${encontrados.size} IMEI(s) completos",
                            Toast.LENGTH_SHORT
                        ).show()
                        mostrarModalHomologacionArcotel()
                    } else {
                        mostrarModalCorporativo(
                            insignia = "CAPTURA SIN NÚMEROS IMEI",
                            titulo = "No se detectó un IMEI de 15 dígitos",
                            subtitulo = "Asegúrate de seleccionar la captura de pantalla donde aparecen los números del código *#06# o de 'Acerca del teléfono'.",
                            icono = TipoIcono.ALERTA,
                            botones = listOf(
                                AccionModal("Seleccionar otra captura", EstiloBotonModal.ACENTO_CIAN) {
                                    selectorCapturaImei.launch("image/*")
                                },
                                AccionModal("Ver guía para sacar *#06#", EstiloBotonModal.SECUNDARIO_BORDE) {
                                    mostrarModalObtenerImeiSinError()
                                },
                                AccionModal("Cerrar", EstiloBotonModal.NEUTRO_CERRAR)
                            )
                        )
                    }
                }
                .addOnFailureListener {
                    dialogoProcesando.dismiss()
                    Toast.makeText(this, "No se pudo leer la imagen seleccionada", Toast.LENGTH_SHORT).show()
                }
        } catch (_: Exception) {
            dialogoProcesando.dismiss()
            Toast.makeText(this, "Error al abrir la captura seleccionada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun extraerImeisDesdeOcr(visionText: Text): List<String> {
        val hallados = mutableListOf<String>()

        fun analizarLinea(lineaCruda: String) {
            val limpia = lineaCruda
                .replace(" ", "")
                .replace("-", "")
                .replace(":", "")
                .replace(".", "")

            Regex("\\d{15}").findAll(limpia).forEach { m ->
                if (validarImeiLuhnGsma(m.value)) {
                    hallados.add(m.value)
                }
            }

            Regex("\\d{16,17}").findAll(limpia).forEach { m ->
                val bloque = m.value
                for (offset in 0..(bloque.length - 15)) {
                    val sub = bloque.substring(offset, offset + 15)
                    if (validarImeiLuhnGsma(sub)) {
                        hallados.add(sub)
                    }
                }
            }
        }

        for (bloque in visionText.textBlocks) {
            for (linea in bloque.lines) {
                analizarLinea(linea.text)
            }
        }
        analizarLinea(visionText.text)
        return hallados.distinct()
    }

    private fun crearCajitaVisualImeis(hw: LecturaHardwareImei): LinearLayout {
        val esOscuro = modoOscuroActivo
        val colorCaja = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_caja else R.color.cnt_gris_caja
        )
        val colorSuperficie = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_superficie else R.color.cnt_blanco
        )
        val colorBorde = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val colorTexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_texto else R.color.cnt_texto_principal
        )
        val colorSubtexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_subtexto else R.color.cnt_texto_secundario
        )
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)
        val colorCianBrillante = ContextCompat.getColor(this, R.color.cnt_celeste_brillante)
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)
        val colorVerdeFondo = ContextCompat.getColor(this, R.color.cnt_verde_suave)
        val colorVerdeBorde = ContextCompat.getColor(this, R.color.cnt_verde_borde)
        val colorVerdeTexto = ContextCompat.getColor(this, R.color.cnt_verde_texto)

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpAPx(12), dpAPx(11), dpAPx(12), dpAPx(11))
            background = crearPastilla(colorCaja, colorCian, radioDp = 15, grosorBordeDp = 1)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpAPx(8) }
        }

        val filaTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpAPx(8) }
        }
        val tvTituloCaja = TextView(this).apply {
            text = "IDENTIFICADORES IMEI DEL EQUIPO"
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.05f
            setTextColor(if (esOscuro) colorCianBrillante else colorAzul)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        filaTop.addView(tvTituloCaja)

        if (hw.imei1Completo.isNotEmpty() || hw.imei2Completo.isNotEmpty()) {
            val btnLimpiar = TextView(this).apply {
                text = "Limpiar"
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorSubtexto)
                setPadding(dpAPx(8), dpAPx(2), dpAPx(8), dpAPx(2))
                background = crearPastilla(colorSuperficie, colorBorde, radioDp = 8)
                setOnClickListener {
                    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                        .remove(KEY_IMEI_1)
                        .remove(KEY_IMEI_2)
                        .apply()
                    dialogoHomologacionActivo?.dismiss()
                    mostrarModalHomologacionArcotel()
                }
            }
            filaTop.addView(btnLimpiar)
        }
        contenedor.addView(filaTop)

        fun crearTarjetaSlotImei(
            etiquetaSlot: String,
            imeiCompleto: String,
            tacHardware: String,
            esUltimo: Boolean
        ): LinearLayout {
            val completo = imeiCompleto.length == 15
            val fondoSlot = if (completo) colorVerdeFondo else colorSuperficie
            val bordeSlot = if (completo) colorVerdeBorde else colorBorde

            val cardSlot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpAPx(11), dpAPx(9), dpAPx(11), dpAPx(9))
                background = crearPastilla(fondoSlot, bordeSlot, radioDp = 12)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { if (!esUltimo) bottomMargin = dpAPx(7) }
            }

            val filaEnc = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvSlot = TextView(this).apply {
                text = etiquetaSlot
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (completo) colorVerdeTexto else (if (esOscuro) colorCianBrillante else colorAzul))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvBadge = TextView(this).apply {
                text = when {
                    completo -> "15 DÍGITOS • COPIAR"
                    tacHardware.length == 8 -> "TAC HARDWARE (8 DÍGITOS)"
                    else -> "PENDIENTE CAPTURA"
                }
                textSize = 8.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (completo) colorVerdeTexto else colorSubtexto)
                setPadding(dpAPx(7), dpAPx(2), dpAPx(7), dpAPx(2))
                background = crearPastilla(
                    if (completo) Color.parseColor("#BBF7D0") else colorCaja,
                    if (completo) colorVerdeBorde else colorBorde,
                    radioDp = 8
                )
            }
            filaEnc.addView(tvSlot)
            filaEnc.addView(tvBadge)

            val tvNumero = TextView(this).apply {
                text = when {
                    completo -> imeiCompleto
                    tacHardware.length == 8 -> "$tacHardware • • • • • • •"
                    else -> "• • • • • • • • • • • • • • •"
                }
                textSize = if (completo) 16.5f else 14.5f
                typeface = Typeface.MONOSPACE
                setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                letterSpacing = 0.08f
                setTextColor(if (completo) colorVerdeTexto else colorTexto)
                setPadding(0, dpAPx(4), 0, dpAPx(2))
            }

            val tvNota = TextView(this).apply {
                text = when {
                    completo -> "Toca esta tarjeta para copiar o usa el botón inferior para auto-llenar ARCOTEL."
                    tacHardware.length == 8 -> "Primeros 8 dígitos leídos del módem. Extrae la captura *#06# para ver los 15."
                    else -> "Presiona 'Extraer IMEI desde Captura (*#06#)' para visualizarlo aquí."
                }
                textSize = 9.5f
                setTextColor(if (completo) colorVerdeTexto else colorSubtexto)
            }

            cardSlot.addView(filaEnc)
            cardSlot.addView(tvNumero)
            cardSlot.addView(tvNota)

            if (completo) {
                instalarEfectoResorte(cardSlot)
                cardSlot.setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    copiarTextoPortapapeles(etiquetaSlot, imeiCompleto, mostrarToast = true)
                }
            } else if (tacHardware.length == 8) {
                instalarEfectoResorte(cardSlot)
                cardSlot.setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    copiarTextoPortapapeles("TAC $etiquetaSlot", tacHardware, mostrarToast = true)
                }
            }

            return cardSlot
        }

        val mostrarSlot2 = hw.soportaDualSlot || hw.imei2Completo.isNotEmpty() || hw.tac2.isNotEmpty()
        contenedor.addView(
            crearTarjetaSlotImei(
                etiquetaSlot = "IMEI 1 • BANDEJA PRINCIPAL",
                imeiCompleto = hw.imei1Completo,
                tacHardware = hw.tac1,
                esUltimo = !mostrarSlot2
            )
        )
        if (mostrarSlot2) {
            contenedor.addView(
                crearTarjetaSlotImei(
                    etiquetaSlot = "IMEI 2 • BANDEJA 2 / eSIM",
                    imeiCompleto = hw.imei2Completo,
                    tacHardware = hw.tac2,
                    esUltimo = true
                )
            )
        }

        return contenedor
    }

    private fun mostrarModalHomologacionArcotel() {
        intentarImportarImeiDesdePortapapeles(silencioso = true)

        val marca = Build.BRAND.orEmpty().replaceFirstChar { it.uppercase() }.ifBlank { "Android" }
        val codigoModelo = Build.MODEL.orEmpty().ifBlank { "Genérico" }
        val hw = leerHardwareImeiYTac()

        copiarTextoPortapapeles("Modelo Equipo", codigoModelo, mostrarToast = false)

        val esOscuro = modoOscuroActivo
        val colorCaja = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_caja else R.color.cnt_gris_caja
        )
        val colorTexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_texto else R.color.cnt_texto_principal
        )
        val colorHint = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_subtexto else R.color.cnt_texto_secundario
        )
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)

        val bloqueExtra = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        bloqueExtra.addView(crearCajitaVisualImeis(hw))

        val tvLabelInput = TextView(this).apply {
            text = "O INGRESA / PEGA UN IMEI MANUALMENTE (15 DÍGITOS)"
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorCian)
            setPadding(dpAPx(2), dpAPx(2), 0, dpAPx(4))
        }
        val etImei = EditText(this).apply {
            hint = "Ej: 354892101234567"
            setHintTextColor(colorHint)
            setTextColor(colorTexto)
            textSize = 13f
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(15))
            setPadding(dpAPx(13), dpAPx(10), dpAPx(13), dpAPx(10))
            background = crearPastilla(colorCaja, colorCian, radioDp = 12)
        }
        bloqueExtra.addView(tvLabelInput)
        bloqueExtra.addView(etImei)

        val botones = mutableListOf<AccionModal>()

        if (hw.imei1Completo.length == 15) {
            botones.add(
                AccionModal("Consultar IMEI 1 en ARCOTEL (${hw.imei1Completo})", EstiloBotonModal.VERDE_CORPORATIVO) {
                    copiarTextoPortapapeles("IMEI 1", hw.imei1Completo, mostrarToast = false)
                    abrirVisorArcotelIntegrado(
                        titulo = "Consulta Oficial IMEI 1 • ARCOTEL",
                        urlPrimaria = URL_ARCOTEL_IMEI_PRIMARIA,
                        urlRespaldo = URL_ARCOTEL_HOMOLOGACION,
                        datoCopiado = "Auto-llenado IMEI 1: ${hw.imei1Completo}",
                        valorAutoLlenado = hw.imei1Completo,
                        esConsultaImei = true
                    )
                }
            )
        }

        if (hw.imei2Completo.length == 15) {
            botones.add(
                AccionModal("Consultar IMEI 2 en ARCOTEL (${hw.imei2Completo})", EstiloBotonModal.PRIMARIO_AZUL) {
                    copiarTextoPortapapeles("IMEI 2", hw.imei2Completo, mostrarToast = false)
                    abrirVisorArcotelIntegrado(
                        titulo = "Consulta Oficial IMEI 2 • ARCOTEL",
                        urlPrimaria = URL_ARCOTEL_IMEI_PRIMARIA,
                        urlRespaldo = URL_ARCOTEL_HOMOLOGACION,
                        datoCopiado = "Auto-llenado IMEI 2: ${hw.imei2Completo}",
                        valorAutoLlenado = hw.imei2Completo,
                        esConsultaImei = true
                    )
                }
            )
        }

        val textoBotonCaptura = if (hw.imei1Completo.isEmpty()) {
            "Extraer IMEI 1 y 2 desde Captura (*#06#)"
        } else {
            "Escanear otra Captura (*#06#)"
        }
        botones.add(
            AccionModal(
                textoBotonCaptura,
                if (hw.imei1Completo.isEmpty()) EstiloBotonModal.PRIMARIO_AZUL else EstiloBotonModal.SECUNDARIO_BORDE,
                cerrarAlTocar = false
            ) {
                selectorCapturaImei.launch("image/*")
            }
        )

        botones.add(
            AccionModal("Consultar IMEI escrito en ARCOTEL", EstiloBotonModal.ACENTO_CIAN, cerrarAlTocar = false) {
                val escrito = etImei.text?.toString()?.trim().orEmpty()
                if (escrito.isEmpty()) {
                    mostrarModalObtenerImeiSinError()
                } else if (validarImeiLuhnGsma(escrito)) {
                    guardarImeisDetectados(listOf(escrito), hw.tac1, hw.tac2)
                    copiarTextoPortapapeles("IMEI", escrito, mostrarToast = false)
                    dialogoHomologacionActivo?.dismiss()
                    abrirVisorArcotelIntegrado(
                        titulo = "Consulta Oficial IMEI • ARCOTEL",
                        urlPrimaria = URL_ARCOTEL_IMEI_PRIMARIA,
                        urlRespaldo = URL_ARCOTEL_HOMOLOGACION,
                        datoCopiado = "Auto-llenado IMEI: $escrito",
                        valorAutoLlenado = escrito,
                        esConsultaImei = true
                    )
                } else {
                    mostrarModalCorporativo(
                        insignia = "REVISIÓN DE ESCRITURA",
                        titulo = "Verifica los 15 dígitos del IMEI",
                        subtitulo = "El número ingresado (${escrito.length}/15 dígitos) no coincide con el dígito verificador oficial GSMA.",
                        icono = TipoIcono.ALERTA,
                        filasDatos = listOf(
                            FilaDatoModal("Número revisado", "$escrito — Verifica cada dígito sin espacios.", esAlerta = true)
                        ),
                        botones = listOf(
                            AccionModal("Cómo obtener mi *#06#", EstiloBotonModal.ACENTO_CIAN) {
                                mostrarModalObtenerImeiSinError()
                            },
                            AccionModal("Corregir", EstiloBotonModal.NEUTRO_CERRAR)
                        )
                    )
                }
            }
        )

        botones.add(
            AccionModal("Obtener *#06# o Ajustes del Teléfono", EstiloBotonModal.SECUNDARIO_BORDE) {
                mostrarModalObtenerImeiSinError()
            }
        )

        botones.add(
            AccionModal("Certificados por Modelo ($codigoModelo)", EstiloBotonModal.SECUNDARIO_BORDE) {
                copiarTextoPortapapeles("Modelo Equipo", codigoModelo, mostrarToast = false)
                abrirVisorArcotelIntegrado(
                    titulo = "Homologación por Modelo • ARCOTEL",
                    urlPrimaria = URL_ARCOTEL_HOMOLOGACION,
                    urlRespaldo = URL_ARCOTEL_IMEI_PRIMARIA,
                    datoCopiado = "Auto-llenado Modelo: $codigoModelo",
                    valorAutoLlenado = codigoModelo,
                    esConsultaImei = false
                )
            }
        )

        botones.add(AccionModal("Cerrar", EstiloBotonModal.NEUTRO_CERRAR))

        dialogoHomologacionActivo = mostrarModalCorporativo(
            insignia = "VERIFICACIÓN OFICIAL • ARCOTEL",
            titulo = "Homologación e IMEI del Equipo",
            subtitulo = "Modelo detectado: $marca • $codigoModelo (auto-llenado listo para ARCOTEL):",
            icono = TipoIcono.ESCUDO,
            vistaExtra = bloqueExtra,
            botones = botones
        )
    }

    private fun mostrarModalObtenerImeiSinError() {
        mostrarModalCorporativo(
            insignia = "GUÍA RÁPIDA SIN ERRORES • ANDROID",
            titulo = "Cómo visualizar y capturar tu IMEI",
            subtitulo = "Sigue cualquiera de estas dos vías para ver tus 15 dígitos y traerlos a la cajita visual:",
            icono = TipoIcono.TELEFONO,
            pasosGuia = listOf(
                "Vía 1 (Teclado *#06#): Toca 'Abrir Teclado con *#06', digita solo el último símbolo # (sin presionar llamar), toma una captura de pantalla y luego elige 'Extraer IMEI desde Captura'.",
                "Vía 2 (Ajustes del Equipo): Toca 'Ir a Acerca del Teléfono', mantén presionado sobre IMEI 1 para copiarlo y regresa aquí; se pegará solo en la cajita."
            ),
            botones = listOf(
                AccionModal("Abrir Teclado con *#06 (Tocar solo #)", EstiloBotonModal.PRIMARIO_AZUL) {
                    Toast.makeText(this, "Presiona únicamente la tecla # al final (NO pulses llamar)", Toast.LENGTH_LONG).show()
                    try {
                        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode("*#06")}")))
                    } catch (_: Exception) {
                        abrirAjustesSeguros(Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS)
                    }
                },
                AccionModal("Ir a Acerca del Teléfono (Ajustes)", EstiloBotonModal.ACENTO_CIAN) {
                    abrirAjustesSeguros(Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS)
                },
                AccionModal("Volver a Homologación", EstiloBotonModal.NEUTRO_CERRAR) {
                    mostrarModalHomologacionArcotel()
                }
            )
        )
    }

    private fun construirScriptAutoLlenadoArcotel(
        valor: String,
        esImei: Boolean,
        forzarReescritura: Boolean
    ): String {
        val escapado = valor
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "")
            .replace("\r", "")

        return """
            (function() {
              try {
                var objetivo = '$escapado';
                if (!objetivo) return 'VACIO';
                var esImei = $esImei;
                var forzar = $forzarReescritura;

                function obtenerDocumentos(docRaiz, lista, profundidad) {
                  if (!docRaiz || profundidad > 3) return;
                  lista.push(docRaiz);
                  var marcos = docRaiz.querySelectorAll('iframe, frame');
                  for (var i = 0; i < marcos.length; i++) {
                    try {
                      var subDoc = marcos[i].contentDocument || (marcos[i].contentWindow && marcos[i].contentWindow.document);
                      if (subDoc) obtenerDocumentos(subDoc, lista, profundidad + 1);
                    } catch (e) {}
                  }
                }

                function esVisible(el) {
                  if (!el || el.disabled || el.readOnly) return false;
                  var st = window.getComputedStyle ? window.getComputedStyle(el) : null;
                  if (st && (st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0')) return false;
                  var rect = el.getBoundingClientRect();
                  return rect.width > 20 && rect.height > 10;
                }

                function escribirValorNativo(input, texto) {
                  if (!forzar && input.dataset && input.dataset.cntUserEdited === '1') return false;
                  input.focus();
                  var descriptor = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                  if (descriptor && descriptor.set) {
                    descriptor.set.call(input, texto);
                  } else {
                    input.value = texto;
                  }
                  input.setAttribute('value', texto);
                  input.dispatchEvent(new Event('input', { bubbles: true }));
                  input.dispatchEvent(new Event('change', { bubbles: true }));
                  input.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true, key: '0' }));
                  input.dispatchEvent(new Event('blur', { bubbles: true }));

                  if (input.dataset) {
                    input.dataset.cntAutofilled = '1';
                    if (!input.dataset.cntListenerAdded) {
                      input.dataset.cntListenerAdded = '1';
                      input.addEventListener('keydown', function() {
                        input.dataset.cntUserEdited = '1';
                      });
                    }
                  }
                  input.style.border = '2px solid #009FE3';
                  input.style.boxShadow = '0 0 0 3px rgba(0,159,227,0.22)';
                  try {
                    input.scrollIntoView({ behavior: 'smooth', block: 'center' });
                  } catch (e) {}
                  return true;
                }

                var docs = [];
                obtenerDocumentos(document, docs, 0);

                var candidatosPrioritarios = [];
                var candidatosGenerales = [];
                var tiposValidos = { '': 1, 'text': 1, 'number': 1, 'tel': 1, 'search': 1 };

                for (var d = 0; d < docs.length; d++) {
                  var inputs = docs[d].querySelectorAll('input');
                  for (var j = 0; j < inputs.length; j++) {
                    var inp = inputs[j];
                    var tipo = (inp.getAttribute('type') || '').toLowerCase();
                    if (!tiposValidos[tipo] || !esVisible(inp)) continue;

                    var meta = [
                      inp.id || '',
                      inp.name || '',
                      inp.placeholder || '',
                      inp.getAttribute('aria-label') || '',
                      inp.className || ''
                    ].join(' ').toLowerCase();

                    if (esImei) {
                      if (meta.indexOf('imei') !== -1 ||
                          meta.indexOf('serie') !== -1 ||
                          meta.indexOf('numero') !== -1 ||
                          meta.indexOf('número') !== -1 ||
                          meta.indexOf('ingrese') !== -1 ||
                          inp.maxLength === 15) {
                        candidatosPrioritarios.push(inp);
                      } else if (meta.indexOf('search') === -1 && meta.indexOf('buscar') === -1) {
                        candidatosGenerales.push(inp);
                      }
                    } else {
                      if (meta.indexOf('modelo') !== -1 ||
                          meta.indexOf('model') !== -1 ||
                          meta.indexOf('equipo') !== -1 ||
                          meta.indexOf('marca') !== -1 ||
                          meta.indexOf('buscar') !== -1) {
                        candidatosPrioritarios.push(inp);
                      } else {
                        candidatosGenerales.push(inp);
                      }
                    }
                  }
                }

                var listaFinal = candidatosPrioritarios.length > 0 ? candidatosPrioritarios : candidatosGenerales;
                if (listaFinal.length > 0) {
                  var elegido = listaFinal[0];
                  if (forzar || elegido.value !== objetivo) {
                    escribirValorNativo(elegido, objetivo);
                  }
                  return 'LLENADO_OK';
                }
                return 'SIN_INPUT';
              } catch (err) {
                return 'ERR';
              }
            })();
        """.trimIndent()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirVisorArcotelIntegrado(
        titulo: String,
        urlPrimaria: String,
        urlRespaldo: String,
        datoCopiado: String,
        valorAutoLlenado: String = "",
        esConsultaImei: Boolean = true
    ) {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val hayInternet = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        if (!hayInternet) {
            mostrarModalCorporativo(
                insignia = "CONEXIÓN REQUERIDA",
                titulo = "Sin acceso a Internet",
                subtitulo = "Para consultar la base en línea de ARCOTEL necesitas conexión Wi-Fi o Datos Móviles activos.",
                icono = TipoIcono.ALERTA,
                filasDatos = listOf(FilaDatoModal("Dato listo en portapapeles", datoCopiado, esExito = true)),
                botones = listOf(AccionModal("Entendido", EstiloBotonModal.PRIMARIO_AZUL))
            )
            return
        }

        val dialogoWeb = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialogoWeb.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val colorNoche = ContextCompat.getColor(this, R.color.cnt_azul_noche)
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F4F8FC"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(colorNoche, colorAzul))
            setPadding(dpAPx(12), dpAPx(10), dpAPx(12), dpAPx(10))
        }

        val colTit = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        colTit.addView(TextView(this).apply {
            text = titulo
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        colTit.addView(TextView(this).apply {
            text = datoCopiado
            textSize = 10f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_celeste_suave))
        })

        val webView = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadsImagesAutomatically = true
                userAgentString = userAgentString.replace("; wv", "")
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        if (valorAutoLlenado.isNotEmpty()) {
            val btnReinyectar = TextView(this).apply {
                text = "Auto-llenar"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dpAPx(9), dpAPx(6), dpAPx(9), dpAPx(6))
                background = crearPastilla(
                    ContextCompat.getColor(this@MainActivity, R.color.cnt_verde_whatsapp),
                    ContextCompat.getColor(this@MainActivity, R.color.cnt_verde_borde),
                    radioDp = 11
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dpAPx(6) }
                setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    copiarTextoPortapapeles("Consulta ARCOTEL", valorAutoLlenado, mostrarToast = false)
                    val scriptForzado = construirScriptAutoLlenadoArcotel(
                        valor = valorAutoLlenado,
                        esImei = esConsultaImei,
                        forzarReescritura = true
                    )
                    webView.evaluateJavascript(scriptForzado) { res ->
                        if (res?.contains("LLENADO_OK") == true) {
                            Toast.makeText(this@MainActivity, "Campo auto-llenado: $valorAutoLlenado", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@MainActivity, "Copiado listo para pegar: $valorAutoLlenado", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            instalarEfectoResorte(btnReinyectar)
            header.addView(btnReinyectar)
        }

        val btnNavegador = TextView(this).apply {
            text = "Chrome ↗"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dpAPx(9), dpAPx(6), dpAPx(9), dpAPx(6))
            background = crearPastilla(colorAzul, colorCian, radioDp = 11)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dpAPx(6) }
            setOnClickListener { abrirEnlaceExterno(urlPrimaria) }
        }

        val btnCerrar = TextView(this).apply {
            text = "✕"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dpAPx(33), dpAPx(33))
            background = crearPastilla(
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_fondo),
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_borde),
                radioDp = 16
            )
            setOnClickListener { dialogoWeb.dismiss() }
        }

        header.addView(colTit)
        header.addView(btnNavegador)
        header.addView(btnCerrar)

        val barraCarga = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpAPx(3))
        }

        val marcoCentral = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val panelEstado = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dpAPx(24), dpAPx(24), dpAPx(24), dpAPx(24))
            setBackgroundColor(Color.parseColor("#F4F8FC"))
        }
        val spinner = ProgressBar(this)
        val tvMensajeCarga = TextView(this).apply {
            text = "Conectando con el portal oficial de homologación..."
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            setPadding(0, dpAPx(12), 0, dpAPx(8))
        }
        val btnAlterno = TextView(this).apply {
            text = "Abrir Portal Alterno / Chrome"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            visibility = View.GONE
            setPadding(dpAPx(16), dpAPx(10), dpAPx(16), dpAPx(10))
            background = crearBotonDegradado(colorNoche, colorCian, radioDp = 13)
            setOnClickListener { abrirEnlaceExterno(urlRespaldo) }
        }
        panelEstado.addView(spinner)
        panelEstado.addView(tvMensajeCarga)
        panelEstado.addView(btnAlterno)

        var usoRespaldo = false
        var cargaCompletada = false
        var avisoAutoLlenadoMostrado = false

        fun ejecutarInyeccionConReintentos() {
            if (valorAutoLlenado.isEmpty()) return
            val scriptNormal = construirScriptAutoLlenadoArcotel(
                valor = valorAutoLlenado,
                esImei = esConsultaImei,
                forzarReescritura = false
            )
            val retrasos = listOf(150L, 750L, 1500L, 2600L)
            for (delayMs in retrasos) {
                handlerUI.postDelayed({
                    if (dialogoWeb.isShowing) {
                        webView.evaluateJavascript(scriptNormal) { res ->
                            if (res?.contains("LLENADO_OK") == true && !avisoAutoLlenadoMostrado) {
                                avisoAutoLlenadoMostrado = true
                                Toast.makeText(
                                    this@MainActivity,
                                    "Campo auto-llenado. Completa la verificación y consulta.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }, delayMs)
            }
        }

        val vigilanciaTimeout = Runnable {
            if (!cargaCompletada) {
                if (!usoRespaldo) {
                    usoRespaldo = true
                    tvMensajeCarga.text = "Conmutando al servidor alterno de ARCOTEL..."
                    webView.loadUrl(urlRespaldo)
                } else {
                    spinner.visibility = View.GONE
                    tvMensajeCarga.text = "El servidor externo de ARCOTEL presenta alta latencia en este momento.\nPuedes continuar en tu navegador externo con tu dato ya copiado."
                    btnAlterno.visibility = View.VISIBLE
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                barraCarga.progress = newProgress
                if (newProgress >= 75) {
                    cargaCompletada = true
                    panelEstado.visibility = View.GONE
                    barraCarga.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                cargaCompletada = true
                panelEstado.visibility = View.GONE
                ejecutarInyeccionConReintentos()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    if (!usoRespaldo) {
                        usoRespaldo = true
                        view?.loadUrl(urlRespaldo)
                    } else {
                        spinner.visibility = View.GONE
                        panelEstado.visibility = View.VISIBLE
                        tvMensajeCarga.text = "El portal externo de ARCOTEL está en mantenimiento temporal o fuera de línea."
                        btnAlterno.visibility = View.VISIBLE
                    }
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                handler?.cancel()
                if (!usoRespaldo) {
                    usoRespaldo = true
                    view?.loadUrl(urlRespaldo)
                } else {
                    spinner.visibility = View.GONE
                    panelEstado.visibility = View.VISIBLE
                    tvMensajeCarga.text = "Por seguridad SSL, continúa la consulta directamente en el navegador Chrome."
                    btnAlterno.visibility = View.VISIBLE
                }
            }
        }

        marcoCentral.addView(webView)
        marcoCentral.addView(panelEstado)

        ViewCompat.setOnApplyWindowInsetsListener(raiz) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            header.setPadding(dpAPx(12), barras.top + dpAPx(8), dpAPx(12), dpAPx(10))
            raiz.setPadding(0, 0, 0, barras.bottom)
            insets
        }

        raiz.addView(header)
        raiz.addView(barraCarga)
        raiz.addView(marcoCentral)

        dialogoWeb.setContentView(raiz)
        dialogoWeb.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            statusBarColor = colorNoche
        }

        dialogoWeb.setOnDismissListener {
            handlerUI.removeCallbacks(vigilanciaTimeout)
            webView.stopLoading()
            webView.destroy()
        }

        dialogoWeb.show()
        handlerUI.postDelayed(vigilanciaTimeout, 7500L)
        webView.loadUrl(urlPrimaria)
    }

    // ================= TELEMETRÍA WI-FI / ROUTER SIN PERMISO DE UBICACIÓN =================

    private fun calcularCanalWifi(frecuenciaMhz: Int): String {
        return when {
            frecuenciaMhz == 2484 -> "Canal 14 • Banda 2.4 GHz ($frecuenciaMhz MHz)"
            frecuenciaMhz in 2412..2472 -> {
                val canal = (frecuenciaMhz - 2407) / 5
                "Canal $canal • Banda 2.4 GHz ($frecuenciaMhz MHz)"
            }
            frecuenciaMhz in 5170..5895 -> {
                val canal = (frecuenciaMhz - 5000) / 5
                "Canal $canal • Banda 5 GHz ($frecuenciaMhz MHz)"
            }
            frecuenciaMhz == 5935 -> "Canal 2 • Banda 6 GHz ($frecuenciaMhz MHz)"
            frecuenciaMhz in 5955..7115 -> {
                val canal = (frecuenciaMhz - 5950) / 5
                "Canal $canal • Banda 6 GHz ($frecuenciaMhz MHz)"
            }
            else -> "Canal automático"
        }
    }

    private fun obtenerEstandarWifi(wifiInfo: WifiInfo?): String {
        if (wifiInfo == null) return "Wi-Fi Estándar"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (wifiInfo.wifiStandard) {
                8 -> return "Wi-Fi 7 (802.11be)"
                6 -> return "Wi-Fi 6 / 6E (802.11ax)"
                5 -> return "Wi-Fi 5 (802.11ac)"
                4 -> return "Wi-Fi 4 (802.11n)"
                1 -> return "Wi-Fi Legacy (802.11a/b/g)"
            }
        }
        return when {
            wifiInfo.frequency >= 5925 -> "Wi-Fi 6E (6 GHz)"
            wifiInfo.frequency >= 4900 -> "Wi-Fi 5 (5 GHz)"
            wifiInfo.frequency in 2400..2500 -> "Wi-Fi 4 (2.4 GHz)"
            else -> "Wi-Fi Estándar"
        }
    }

    private fun obtenerIpPuertaEnlace(cm: ConnectivityManager): String {
        try {
            val linkProps = cm.getLinkProperties(cm.activeNetwork)
            val rutaDefault = linkProps?.routes?.firstOrNull { route ->
                route.isDefaultRoute && route.gateway is Inet4Address
            } ?: linkProps?.routes?.firstOrNull { route ->
                val gw = route.gateway
                gw is Inet4Address && gw.hostAddress != "0.0.0.0"
            }
            val ip = (rutaDefault?.gateway as? Inet4Address)?.hostAddress.orEmpty()
            if (ip.isNotBlank() && ip != "0.0.0.0") return ip
        } catch (_: Throwable) {
        }

        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val gw = wm?.dhcpInfo?.gateway ?: 0
            if (gw != 0) {
                "${gw and 0xff}.${gw shr 8 and 0xff}.${gw shr 16 and 0xff}.${gw shr 24 and 0xff}"
            } else {
                ""
            }
        } catch (_: Throwable) {
            ""
        }
    }

    private fun construirFichaTecnicaEnlace(): FichaTecnicaEnlace {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cap = cm.getNetworkCapabilities(cm.activeNetwork)
        val esWifi = cap?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val equipo = "${obtenerNombreComercialEquipo()} • Android ${Build.VERSION.RELEASE}"

        if (esWifi) {
            var wifiInfo: WifiInfo? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                wifiInfo = cap?.transportInfo as? WifiInfo
            }
            if (wifiInfo == null) {
                try {
                    val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    @Suppress("DEPRECATION")
                    wifiInfo = wm?.connectionInfo
                } catch (_: Throwable) {
                }
            }

            val estandar = obtenerEstandarWifi(wifiInfo)
            val linkMbps = wifiInfo?.linkSpeed ?: -1
            val rssi = wifiInfo?.rssi ?: -127
            val freq = wifiInfo?.frequency ?: -1

            val servicioTxt = buildString {
                append(estandar)
                if (linkMbps > 0) append(" • Enlace $linkMbps Mbps")
            }

            val canalBase = if (freq > 0) calcularCanalWifi(freq) else "Canal automático"
            val canalTxt = if (rssi in -115..-15) "$canalBase ($rssi dBm)" else canalBase

            val ipGw = obtenerIpPuertaEnlace(cm)
            val routerInicial = when {
                ipGw == "192.168.100.1" -> "Detectando ONT ($ipGw)..."
                ipGw.isNotBlank() -> "Detectando router ($ipGw)..."
                else -> "Puerta de enlace local"
            }

            return FichaTecnicaEnlace(
                esWifi = true,
                equipo = equipo,
                tipoServicio = servicioTxt,
                canalBanda = canalTxt,
                routerInicial = routerInicial,
                ipGateway = ipGw
            )
        } else {
            val chipDatos = listaBandejasDetectadas.firstOrNull { it.tieneDatosAsignados }
                ?: listaBandejasDetectadas.firstOrNull()
            val tipoSim = when {
                chipDatos == null -> "Red Celular"
                chipDatos.esEsim -> "eSIM (Bandeja ${chipDatos.numeroBandeja})"
                else -> "SIM Física (Bandeja ${chipDatos.numeroBandeja})"
            }
            val operadora = chipDatos?.operadora ?: tvOperador.text.toString()

            return FichaTecnicaEnlace(
                esWifi = false,
                equipo = equipo,
                tipoServicio = "Datos Móviles • ${tvTecnologiaRed.text}",
                canalBanda = "$tipoSim • Señal ${tvCalidadSenal.text}",
                routerInicial = "Radiobase $operadora",
                ipGateway = ""
            )
        }
    }

    private fun detectarModeloRouterUpnp(ipGateway: String): String {
        val etiquetaFallback = when {
            ipGateway == "192.168.100.1" -> "ONT Fibra Óptica • IP 192.168.100.1"
            ipGateway.isNotBlank() -> "Router Local • IP $ipGateway"
            else -> "Puerta de enlace estándar"
        }
        if (ipGateway.isBlank()) return etiquetaFallback

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 900
                broadcast = true
            }
            val consultaSsdp = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\n" +
                    "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)

            // Envía multicast SSDP y unicast directo a la IP del router
            val destinos = listOf(
                InetSocketAddress(InetAddress.getByName("239.255.255.250"), 1900),
                InetSocketAddress(InetAddress.getByName(ipGateway), 1900)
            )
            for (dest in destinos) {
                try {
                    socket.send(DatagramPacket(consultaSsdp, consultaSsdp.size, dest))
                } catch (_: Exception) {
                }
            }

            var locationUrl = ""
            val buf = ByteArray(2048)
            val limiteTiempo = SystemClock.elapsedRealtime() + 1000L

            while (SystemClock.elapsedRealtime() < limiteTiempo) {
                try {
                    val paquete = DatagramPacket(buf, buf.size)
                    socket.receive(paquete)
                    val respuesta = String(paquete.data, 0, paquete.length, Charsets.UTF_8)
                    val matchLoc = Regex("(?im)^LOCATION:\\s*(http://[^\\r\\n]+)").find(respuesta)
                    val urlEncontrada = matchLoc?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    if (urlEncontrada.isNotEmpty()) {
                        locationUrl = urlEncontrada
                        if (urlEncontrada.contains(ipGateway)) break
                    }
                } catch (_: Exception) {
                    break
                }
            }

            if (locationUrl.isNotEmpty()) {
                val conn = (URL(locationUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 900
                    readTimeout = 900
                    requestMethod = "GET"
                }
                if (conn.responseCode in 200..299) {
                    val xml = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()

                    fun extraerTagXml(tag: String): String {
                        return Regex("(?is)<$tag>([^<]+)</$tag>")
                            .find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    }

                    val fabricante = extraerTagXml("manufacturer")
                    val modelo = extraerTagXml("modelName")
                    val nombreAmigable = extraerTagXml("friendlyName")

                    val nombreEquipoRed = when {
                        fabricante.isNotBlank() && modelo.isNotBlank() -> {
                            if (modelo.startsWith(fabricante, ignoreCase = true)) modelo
                            else "$fabricante $modelo"
                        }
                        modelo.isNotBlank() -> modelo
                        nombreAmigable.isNotBlank() -> nombreAmigable
                        fabricante.isNotBlank() -> fabricante
                        else -> ""
                    }

                    if (nombreEquipoRed.isNotBlank()) {
                        val limpio = nombreEquipoRed.take(28).trim()
                        return "$limpio • IP $ipGateway"
                    }
                } else {
                    conn.disconnect()
                }
            }
        } catch (_: Throwable) {
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
        return etiquetaFallback
    }

    // ================= MEDIDOR DE VELOCIDAD REAL MULTIHILO + AUTO-LIMPIEZA =================

    private fun mostrarModalVelocimetro() {
        val dialogo = Dialog(this)
        dialogo.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val esOscuro = modoOscuroActivo
        val colorSuperficie = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_superficie else R.color.cnt_blanco
        )
        val colorCaja = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_caja else R.color.cnt_gris_caja
        )
        val colorBorde = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val colorTexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_texto else R.color.cnt_texto_principal
        )
        val colorSubtexto = ContextCompat.getColor(
            this, if (esOscuro) R.color.cnt_oscuro_subtexto else R.color.cnt_texto_secundario
        )
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)
        val colorCianBrillante = ContextCompat.getColor(this, R.color.cnt_celeste_brillante)
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)
        val colorAzulProfundo = ContextCompat.getColor(this, R.color.cnt_azul_profundo)

        val fichaInicial = construirFichaTecnicaEnlace()

        val contenedorRaiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpAPx(16), dpAPx(14), dpAPx(16), dpAPx(14))
            background = crearPastilla(colorSuperficie, colorBorde, radioDp = 22)
        }

        val tvTitulo = TextView(this).apply {
            text = "MEDIDOR DE VELOCIDAD EN VIVO • CNT EP"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorCian)
            gravity = Gravity.CENTER
        }
        val tvRedActual = TextView(this).apply {
            text = "Conexión activa: ${tvConexionActiva.text}"
            textSize = 10.5f
            setTextColor(colorSubtexto)
            gravity = Gravity.CENTER
            setPadding(0, dpAPx(1), 0, dpAPx(4))
        }

        val vistaVelocimetro = SpeedGaugeView(this, esOscuro).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpAPx(165)
            )
        }

        val filaMetricas = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(6) }
        }

        fun crearCajaMetrica(etiqueta: String): Pair<LinearLayout, TextView> {
            val tvValor = TextView(this).apply {
                text = "--"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorTexto)
                gravity = Gravity.CENTER
            }
            val tvLbl = TextView(this).apply {
                text = etiqueta
                textSize = 8.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorCian)
                gravity = Gravity.CENTER
            }
            val caja = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dpAPx(5), dpAPx(7), dpAPx(5), dpAPx(7))
                background = crearPastilla(colorCaja, colorBorde, radioDp = 12)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dpAPx(3)
                    marginEnd = dpAPx(3)
                }
                addView(tvLbl)
                addView(tvValor)
            }
            return Pair(caja, tvValor)
        }

        val (cajaPing, tvPingValor) = crearCajaMetrica("PING (ms)")
        val (cajaBajada, tvBajadaValor) = crearCajaMetrica("BAJADA (Mbps)")
        val (cajaSubida, tvSubidaValor) = crearCajaMetrica("SUBIDA (Mbps)")

        filaMetricas.addView(cajaPing)
        filaMetricas.addView(cajaBajada)
        filaMetricas.addView(cajaSubida)

        // FICHA TÉCNICA DE CONEXIÓN (EQUIPO, SERVICIO, CANAL Y ROUTER)
        val cajaFichaTecnica = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpAPx(10), dpAPx(8), dpAPx(10), dpAPx(8))
            background = crearPastilla(colorCaja, colorBorde, radioDp = 13)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(8) }
        }

        val tvHeaderFicha = TextView(this).apply {
            text = "FICHA TÉCNICA DE CONEXIÓN Y ENLACE"
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.05f
            setTextColor(if (esOscuro) colorCianBrillante else colorAzul)
            setPadding(0, 0, 0, dpAPx(5))
        }
        cajaFichaTecnica.addView(tvHeaderFicha)

        fun crearCeldaFicha(etiqueta: String, valorInicial: String): Pair<LinearLayout, TextView> {
            val tvTit = TextView(this).apply {
                text = etiqueta
                textSize = 8.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorSubtexto)
            }
            val tvDato = TextView(this).apply {
                text = valorInicial
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorTexto)
                maxLines = 2
            }
            val celda = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpAPx(7), dpAPx(5), dpAPx(7), dpAPx(5))
                background = crearPastilla(colorSuperficie, colorBorde, radioDp = 9)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                addView(tvTit)
                addView(tvDato)
            }
            return Pair(celda, tvDato)
        }

        val filaFicha1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }
        val (celdaEquipo, tvFichaEquipo) = crearCeldaFicha("EQUIPO MÓVIL", fichaInicial.equipo)
        (celdaEquipo.layoutParams as LinearLayout.LayoutParams).marginEnd = dpAPx(3)
        val (celdaServicio, tvFichaServicio) = crearCeldaFicha("TIPO DE SERVICIO", fichaInicial.tipoServicio)
        (celdaServicio.layoutParams as LinearLayout.LayoutParams).marginStart = dpAPx(3)
        filaFicha1.addView(celdaEquipo)
        filaFicha1.addView(celdaServicio)

        val filaFicha2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(5) }
        }
        val (celdaCanal, tvFichaCanal) = crearCeldaFicha(
            if (fichaInicial.esWifi) "CANAL / FRECUENCIA" else "CHIP Y COBERTURA",
            fichaInicial.canalBanda
        )
        (celdaCanal.layoutParams as LinearLayout.LayoutParams).marginEnd = dpAPx(3)
        val (celdaRouter, tvFichaRouter) = crearCeldaFicha(
            if (fichaInicial.esWifi) "ROUTER / PUERTA ENLACE" else "NODO DE RED",
            fichaInicial.routerInicial
        )
        (celdaRouter.layoutParams as LinearLayout.LayoutParams).marginStart = dpAPx(3)
        filaFicha2.addView(celdaCanal)
        filaFicha2.addView(celdaRouter)

        cajaFichaTecnica.addView(filaFicha1)
        cajaFichaTecnica.addView(filaFicha2)

        val tvVeredicto = TextView(this).apply {
            text = "Preparando prueba multihilo..."
            textSize = 10.5f
            setTextColor(colorSubtexto)
            gravity = Gravity.CENTER
            setPadding(dpAPx(6), dpAPx(8), dpAPx(6), dpAPx(8))
        }

        val filaBotones = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }

        val btnCerrar = TextView(this).apply {
            text = "Cerrar y Limpiar"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTexto)
            gravity = Gravity.CENTER
            setPadding(dpAPx(10), dpAPx(10), dpAPx(10), dpAPx(10))
            background = crearPastilla(colorCaja, colorBorde, radioDp = 14)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpAPx(5)
            }
        }

        val btnIniciar = TextView(this).apply {
            text = "Iniciar Test"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dpAPx(10), dpAPx(10), dpAPx(10), dpAPx(10))
            background = crearBotonDegradado(colorAzulProfundo, colorAzul, radioDp = 14)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dpAPx(5)
            }
        }

        instalarEfectoResorte(btnCerrar)
        instalarEfectoResorte(btnIniciar)

        filaBotones.addView(btnCerrar)
        filaBotones.addView(btnIniciar)

        contenedorRaiz.addView(tvTitulo)
        contenedorRaiz.addView(tvRedActual)
        contenedorRaiz.addView(vistaVelocimetro)
        contenedorRaiz.addView(filaMetricas)
        contenedorRaiz.addView(cajaFichaTecnica)
        contenedorRaiz.addView(tvVeredicto)
        contenedorRaiz.addView(filaBotones)

        dialogo.setContentView(contenedorRaiz)
        dialogo.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogo.window?.setDimAmount(0.68f)
        dialogo.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.93f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val cancelado = AtomicBoolean(false)
        val ejecutando = AtomicBoolean(false)

        fun limpiarEstadoVelocimetro() {
            cancelado.set(true)
            ejecutando.set(false)
            tvPingValor.text = "--"
            tvBajadaValor.text = "--"
            tvSubidaValor.text = "--"
            vistaVelocimetro.reiniciar()
            tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO
        }

        fun lanzarPruebaReal() {
            val fichaActualizada = construirFichaTecnicaEnlace()
            tvRedActual.text = "Conexión activa: ${tvConexionActiva.text}"
            tvFichaEquipo.text = fichaActualizada.equipo
            tvFichaServicio.text = fichaActualizada.tipoServicio
            tvFichaCanal.text = fichaActualizada.canalBanda
            tvFichaRouter.text = fichaActualizada.routerInicial

            if (fichaActualizada.esWifi && fichaActualizada.ipGateway.isNotBlank()) {
                ejecutorRed.execute {
                    val infoRouter = detectarModeloRouterUpnp(fichaActualizada.ipGateway)
                    if (!cancelado.get()) {
                        handlerUI.post { tvFichaRouter.text = infoRouter }
                    }
                }
            }

            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val hayInternet = cm.getNetworkCapabilities(cm.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            if (!hayInternet) {
                limpiarEstadoVelocimetro()
                tvVeredicto.text = "Sin salida a Internet. Enciende tus datos móviles o configura el APN."
                return
            }

            if (ejecutando.getAndSet(true)) return
            cancelado.set(false)
            btnIniciar.text = "Midiendo..."
            btnIniciar.alpha = 0.65f
            tvPingValor.text = "..."
            tvBajadaValor.text = "--"
            tvSubidaValor.text = "--"
            tvVeredicto.text = "Calibrando latencia de red (Ping)..."
            vistaVelocimetro.actualizarEstado(0f, "Midiendo Ping...", esSubida = false)

            ejecutorRed.execute {
                val pingMs = medirLatenciaRealMs(cancelado)
                if (cancelado.get()) return@execute

                handlerUI.post {
                    tvPingValor.text = if (pingMs > 0) "$pingMs ms" else "N/D"
                    vistaVelocimetro.actualizarEstado(0f, "Descarga (4 hilos)...", esSubida = false)
                    tvVeredicto.text = "Midiendo velocidad real de bajada..."
                }

                val bajadaMbps = medirDescargaMultihiloMbps(cancelado) { mbpsVivo ->
                    if (!cancelado.get()) {
                        handlerUI.post {
                            vistaVelocimetro.actualizarEstado(mbpsVivo, "Bajada en vivo", esSubida = false)
                            tvBajadaValor.text = String.format(Locale.US, "%.1f", mbpsVivo)
                        }
                    }
                }
                if (cancelado.get()) return@execute

                handlerUI.post {
                    tvBajadaValor.text = String.format(Locale.US, "%.1f", bajadaMbps)
                    vistaVelocimetro.actualizarEstado(0f, "Subida confirmada...", esSubida = true)
                    tvVeredicto.text = "Midiendo caudal real de subida..."
                }

                val subidaMbps = medirSubidaConfirmadaMbps(cancelado) { mbpsVivo ->
                    if (!cancelado.get()) {
                        handlerUI.post {
                            vistaVelocimetro.actualizarEstado(mbpsVivo, "Subida en vivo", esSubida = true)
                            tvSubidaValor.text = String.format(Locale.US, "%.1f", subidaMbps)
                        }
                    }
                }
                if (cancelado.get()) return@execute

                handlerUI.post {
                    ejecutando.set(false)
                    btnIniciar.text = "Repetir Test"
                    btnIniciar.alpha = 1f
                    tvSubidaValor.text = String.format(Locale.US, "%.1f", subidaMbps)
                    vistaVelocimetro.actualizarEstado(bajadaMbps, "Prueba completada", esSubida = false)
                    tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO

                    tvVeredicto.text = when {
                        bajadaMbps <= 0.05f && pingMs <= 0 -> "No se recibió tráfico de datos. Verifica cobertura o APN."
                        bajadaMbps >= 25f -> "Conexión Excelente: Apta para streaming 4K, videollamadas y juegos."
                        bajadaMbps >= 8f -> "Conexión Buena: Óptima para video HD, redes sociales y trabajo."
                        bajadaMbps >= 2f -> "Conexión Moderada: Funcional para navegación web y mensajería."
                        else -> "Velocidad Baja: Prueba 'Refrescar Red' o revisa el nivel de cobertura."
                    }
                }
            }
        }

        btnIniciar.setOnClickListener { lanzarPruebaReal() }
        btnCerrar.setOnClickListener {
            limpiarEstadoVelocimetro()
            dialogo.dismiss()
        }
        dialogo.setOnDismissListener {
            limpiarEstadoVelocimetro()
        }

        contenedorRaiz.scaleX = 0.92f
        contenedorRaiz.scaleY = 0.92f
        contenedorRaiz.alpha = 0f
        dialogo.show()
        contenedorRaiz.animate()
            .scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(220L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()

        lanzarPruebaReal()
    }

    private fun medirLatenciaRealMs(cancelado: AtomicBoolean): Int {
        val endpoints = listOf(
            "https://connectivitycheck.gstatic.com/generate_204",
            "https://www.google.com/generate_204",
            "https://1.1.1.1/cdn-cgi/trace"
        )
        for (urlStr in endpoints) {
            if (cancelado.get()) return -1
            try {
                val warm = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                    setRequestProperty("Connection", "keep-alive")
                }
                warm.responseCode
                warm.inputStream?.close()

                val muestras = mutableListOf<Long>()
                repeat(5) {
                    if (cancelado.get()) return -1
                    val t0 = SystemClock.elapsedRealtime()
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 2500
                        readTimeout = 2500
                        useCaches = false
                        setRequestProperty("Connection", "keep-alive")
                    }
                    val code = conn.responseCode
                    conn.inputStream?.close()
                    val rtt = SystemClock.elapsedRealtime() - t0
                    if (code in 200..299 && rtt > 0) {
                        muestras.add(rtt)
                    }
                }
                if (muestras.isNotEmpty()) {
                    muestras.sort()
                    return muestras[muestras.size / 2].toInt().coerceAtLeast(1)
                }
            } catch (_: Exception) {
            }
        }
        return -1
    }

    private fun medirDescargaMultihiloMbps(
        cancelado: AtomicBoolean,
        onProgreso: (Float) -> Unit
    ): Float {
        val numHilos = 4
        val warmupMs = 550L
        val duracionTotalMs = 5100L

        val bytesTotales = AtomicLong(0L)
        val bytesPostWarmup = AtomicLong(0L)
        val latch = CountDownLatch(numHilos)
        val inicioGlobal = SystemClock.elapsedRealtime()

        for (hilo in 0 until numHilos) {
            ejecutorRed.execute {
                try {
                    val urls = listOf(
                        "https://speed.cloudflare.com/__down?bytes=25000000&h=$hilo&t=${System.nanoTime()}",
                        "https://proof.ovh.net/files/10Mb.dat?h=$hilo&t=${System.nanoTime()}"
                    )
                    for (u in urls) {
                        if (cancelado.get() || SystemClock.elapsedRealtime() - inicioGlobal >= duracionTotalMs) break
                        try {
                            val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 4000
                                readTimeout = 4000
                                useCaches = false
                                setRequestProperty("Accept-Encoding", "identity")
                            }
                            if (conn.responseCode in 200..299) {
                                val buffer = ByteArray(65536)
                                conn.inputStream.use { input ->
                                    while (!cancelado.get()) {
                                        val ahora = SystemClock.elapsedRealtime()
                                        if (ahora - inicioGlobal >= duracionTotalMs) break
                                        val n = input.read(buffer)
                                        if (n <= 0) break
                                        bytesTotales.addAndGet(n.toLong())
                                        if (SystemClock.elapsedRealtime() - inicioGlobal >= warmupMs) {
                                            bytesPostWarmup.addAndGet(n.toLong())
                                        }
                                    }
                                }
                                conn.disconnect()
                                break
                            } else {
                                conn.disconnect()
                            }
                        } catch (_: Exception) {
                        }
                    }
                } finally {
                    latch.countDown()
                }
            }
        }

        var mbpsSuavizado = 0f
        while (!cancelado.get()) {
            val terminado = latch.await(120L, TimeUnit.MILLISECONDS)
            val transcurrido = SystemClock.elapsedRealtime() - inicioGlobal
            val mbpsInst = if (transcurrido <= warmupMs + 180L) {
                (bytesTotales.get() * 8f) / (transcurrido.coerceAtLeast(1L) * 1000f)
            } else {
                val tUtil = (transcurrido - warmupMs).coerceAtLeast(1L)
                (bytesPostWarmup.get() * 8f) / (tUtil * 1000f)
            }
            if (mbpsInst > 0f) {
                mbpsSuavizado = if (mbpsSuavizado == 0f) mbpsInst else (mbpsSuavizado * 0.42f + mbpsInst * 0.58f)
                onProgreso(mbpsSuavizado)
            }
            if (terminado || transcurrido >= duracionTotalMs + 250L) break
        }

        val duracionFinal = (SystemClock.elapsedRealtime() - inicioGlobal)
        val postBytes = bytesPostWarmup.get()
        return if (postBytes > 65536L && duracionFinal > warmupMs) {
            (postBytes * 8f) / ((duracionFinal - warmupMs).coerceAtLeast(1L) * 1000f)
        } else {
            (bytesTotales.get() * 8f) / (duracionFinal.coerceAtLeast(1L) * 1000f)
        }
    }

    private fun medirSubidaConfirmadaMbps(
        cancelado: AtomicBoolean,
        onProgreso: (Float) -> Unit
    ): Float {
        var endpointSubida = "https://speed.cloudflare.com/__up"
        try {
            val warm = (URL(endpointSubida).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3500
                readTimeout = 3500
                setFixedLengthStreamingMode(8192)
            }
            warm.outputStream.use { it.write(ByteArray(8192)) }
            val warmCode = warm.responseCode
            warm.disconnect()
            if (warmCode !in 200..299) {
                endpointSubida = "https://httpbin.org/post"
            }
        } catch (_: Exception) {
            endpointSubida = "https://httpbin.org/post"
        }

        val numHilos = 2
        val duracionMs = 4200L
        val tamanoBloque = if (endpointSubida.contains("cloudflare")) 196608 else 65536
        val datosPrueba = ByteArray(tamanoBloque) { 0x4B.toByte() }
        val bytesConfirmados = AtomicLong(0L)
        val latch = CountDownLatch(numHilos)
        val inicio = SystemClock.elapsedRealtime()

        for (h in 0 until numHilos) {
            ejecutorRed.execute {
                try {
                    while (!cancelado.get() && SystemClock.elapsedRealtime() - inicio < duracionMs) {
                        try {
                            val conn = (URL("$endpointSubida?t=${System.nanoTime()}").openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                doOutput = true
                                connectTimeout = 3500
                                readTimeout = 4000
                                useCaches = false
                                setFixedLengthStreamingMode(tamanoBloque)
                                setRequestProperty("Content-Type", "application/octet-stream")
                                setRequestProperty("Connection", "keep-alive")
                            }
                            conn.outputStream.use { out ->
                                var offset = 0
                                while (offset < tamanoBloque && !cancelado.get()) {
                                    val len = min(32768, tamanoBloque - offset)
                                    out.write(datosPrueba, offset, len)
                                    offset += len
                                }
                                out.flush()
                            }
                            val code = conn.responseCode
                            conn.inputStream?.close()
                            if (code in 200..299) {
                                bytesConfirmados.addAndGet(tamanoBloque.toLong())
                            }
                        } catch (_: Exception) {
                            break
                        }
                    }
                } finally {
                    latch.countDown()
                }
            }
        }

        var mbpsSuavizado = 0f
        while (!cancelado.get()) {
            val fin = latch.await(140L, TimeUnit.MILLISECONDS)
            val transcurrido = (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
            val confirmados = bytesConfirmados.get()
            if (confirmados > 0L) {
                val mbps = (confirmados * 8f) / (transcurrido * 1000f)
                mbpsSuavizado = if (mbpsSuavizado == 0f) mbps else (mbpsSuavizado * 0.45f + mbps * 0.55f)
                onProgreso(mbpsSuavizado)
            }
            if (fin || transcurrido >= duracionMs + 400L) break
        }

        val totalMs = (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
        return (bytesConfirmados.get() * 8f) / (totalMs * 1000f)
    }

    // ================= CHATBOT ASISTENTE VIRTUAL NEVA =================

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirChatbotNevaIntegrado() {
        val resumenTecnico = construirTextoReporte()
        copiarTextoPortapapeles("Diagnóstico CNT", resumenTecnico, mostrarToast = false)

        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val hayRed = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        if (!hayRed) {
            mostrarModalCorporativo(
                insignia = "ASISTENTE VIRTUAL NEVA • CNT EP",
                titulo = "Conexión necesaria para Chatear",
                subtitulo = "Tu teléfono aún no tiene salida activa a Internet para conectar con el asistente en línea.",
                icono = TipoIcono.ROBOT,
                filasDatos = listOf(
                    FilaDatoModal("Con Datos Móviles", "Toca primero 'Configurar APN / eSIM' o 'Refrescar Red'"),
                    FilaDatoModal("Con Wi-Fi", "Conéctate a una red Wi-Fi para conversar con NEVA 24/7")
                ),
                botones = listOf(
                    AccionModal("Configurar APN CNT", EstiloBotonModal.PRIMARIO_AZUL) { mostrarAsistenteApnCorporativo() },
                    AccionModal("Cerrar", EstiloBotonModal.NEUTRO_CERRAR)
                )
            )
            return
        }

        val dialogoChat = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialogoChat.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val colorNoche = ContextCompat.getColor(this, R.color.cnt_azul_noche)
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)
        val colorCian = ContextCompat.getColor(this, R.color.cnt_celeste_cian)

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val barraSuperior = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(colorNoche, colorAzul))
            setPadding(dpAPx(12), dpAPx(10), dpAPx(12), dpAPx(10))
        }

        val iconoHeader = ImageView(this).apply {
            val bmp = bitmapRobotCache
            if (bmp != null) {
                setImageDrawable(BitmapDrawable(resources, bmp).apply { isFilterBitmap = true; setAntiAlias(true) })
            } else {
                setImageDrawable(IconoVectorialCntDrawable(TipoIcono.ROBOT, Color.WHITE))
            }
            layoutParams = LinearLayout.LayoutParams(dpAPx(32), dpAPx(32)).apply { marginEnd = dpAPx(9) }
        }

        val colTitulos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        colTitulos.addView(TextView(this).apply {
            text = "Asistente Virtual NEVA"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        colTitulos.addView(TextView(this).apply {
            text = "En línea 24/7 • Diagnóstico copiado para pegar"
            textSize = 10f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_celeste_suave))
        })

        val btnExterno = TextView(this).apply {
            text = "Navegador ↗"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dpAPx(9), dpAPx(5), dpAPx(9), dpAPx(5))
            background = crearPastilla(colorAzul, colorCian, radioDp = 10)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dpAPx(8) }
            setOnClickListener { abrirEnlaceExterno(URL_CHATBOT_NEVA) }
        }

        val btnCerrarChat = TextView(this).apply {
            text = "✕"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dpAPx(34), dpAPx(34))
            background = crearPastilla(
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_fondo),
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_borde),
                radioDp = 17
            )
            setOnClickListener { dialogoChat.dismiss() }
        }

        barraSuperior.addView(iconoHeader)
        barraSuperior.addView(colTitulos)
        barraSuperior.addView(btnExterno)
        barraSuperior.addView(btnCerrarChat)

        val barraProgreso = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpAPx(3))
        }

        val marcoChat = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val webView = WebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                javaScriptCanOpenWindowsAutomatically = true
                loadsImagesAutomatically = true
                useWideViewPort = false
                loadWithOverviewMode = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = userAgentString.replace("; wv", "")
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        val panelCargaChat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            setPadding(dpAPx(28), dpAPx(28), dpAPx(28), dpAPx(28))
        }
        val spinnerChat = ProgressBar(this)
        val tvEstadoChat = TextView(this).apply {
            text = "Iniciando conversación con NEVA..."
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            setPadding(0, dpAPx(12), 0, dpAPx(8))
        }
        val btnAbrirChromeChat = TextView(this).apply {
            text = "Continuar Chat en Chrome"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            visibility = View.GONE
            setPadding(dpAPx(16), dpAPx(10), dpAPx(16), dpAPx(10))
            background = crearBotonDegradado(colorNoche, colorCian, radioDp = 13)
            setOnClickListener {
                dialogoChat.dismiss()
                abrirEnlaceExterno(URL_CHATBOT_NEVA)
            }
        }
        panelCargaChat.addView(spinnerChat)
        panelCargaChat.addView(tvEstadoChat)
        panelCargaChat.addView(btnAbrirChromeChat)

        val scriptAperturaSegura = """
            (function() {
              try {
                var cajaTexto = document.querySelector('input[placeholder*="consulta"], textarea[placeholder*="consulta"], input[type="text"]');
                if (!cajaTexto) {
                  var disparador = document.querySelector('.cipher-robot-img, img[alt*="Robot"], img[src*="robot"]');
                  if (disparador) {
                    disparador.click();
                    if (disparador.parentElement) disparador.parentElement.click();
                  }
                }
              } catch(e) {}
            })();
        """.trimIndent()

        var chatListo = false
        val timeoutChat = Runnable {
            if (!chatListo) {
                panelCargaChat.visibility = View.GONE
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                barraProgreso.progress = newProgress
                if (newProgress >= 80 && !chatListo) {
                    chatListo = true
                    panelCargaChat.animate().alpha(0f).setDuration(200L).withEndAction {
                        panelCargaChat.visibility = View.GONE
                    }.start()
                }
                barraProgreso.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val destino = request?.url ?: return false
                val esquema = destino.scheme.orEmpty().lowercase()
                if (esquema != "http" && esquema != "https") {
                    abrirEnlaceExterno(destino.toString())
                    return true
                }
                val host = destino.host.orEmpty().lowercase()
                if (!host.contains("cnt.gob.ec") && !host.contains("cnt.com.ec")) {
                    abrirEnlaceExterno(destino.toString())
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                chatListo = true
                panelCargaChat.visibility = View.GONE
                view?.evaluateJavascript(scriptAperturaSegura, null)
                handlerUI.postDelayed({ view?.evaluateJavascript(scriptAperturaSegura, null) }, 800L)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    spinnerChat.visibility = View.GONE
                    panelCargaChat.alpha = 1f
                    panelCargaChat.visibility = View.VISIBLE
                    tvEstadoChat.text = "Tu red restringió el visor interno.\nPuedes abrir el Asistente NEVA directamente en Chrome."
                    btnAbrirChromeChat.visibility = View.VISIBLE
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                handler?.cancel()
                spinnerChat.visibility = View.GONE
                panelCargaChat.alpha = 1f
                panelCargaChat.visibility = View.VISIBLE
                tvEstadoChat.text = "Para validar el certificado institucional en este equipo, continúa el chat en Chrome."
                btnAbrirChromeChat.visibility = View.VISIBLE
            }
        }

        marcoChat.addView(webView)
        marcoChat.addView(panelCargaChat)

        ViewCompat.setOnApplyWindowInsetsListener(contenedor) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            barraSuperior.setPadding(dpAPx(12), barras.top + dpAPx(8), dpAPx(12), dpAPx(10))
            contenedor.setPadding(0, 0, 0, barras.bottom)
            insets
        }

        contenedor.addView(barraSuperior)
        contenedor.addView(barraProgreso)
        contenedor.addView(marcoChat)

        dialogoChat.setContentView(contenedor)
        dialogoChat.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            statusBarColor = colorNoche
        }

        dialogoChat.setOnDismissListener {
            handlerUI.removeCallbacks(timeoutChat)
            webView.stopLoading()
            webView.destroy()
        }

        dialogoChat.show()
        handlerUI.postDelayed(timeoutChat, 5000L)
        webView.requestFocus(View.FOCUS_DOWN)
        webView.loadUrl(URL_CHATBOT_NEVA)
    }

    // ================= UTILIDADES Y POLÍTICA DE PRIVACIDAD =================

    private fun actualizarCajaAlerta(mensaje: String, etiqueta: String, esAlertaRojoPastel: Boolean) {
        val colorFondo = ContextCompat.getColor(
            this, if (esAlertaRojoPastel) R.color.cnt_rojo_pastel else R.color.cnt_verde_suave
        )
        val colorBorde = ContextCompat.getColor(
            this, if (esAlertaRojoPastel) R.color.cnt_rojo_borde else R.color.cnt_verde_borde
        )
        val colorTexto = ContextCompat.getColor(
            this, if (esAlertaRojoPastel) R.color.cnt_rojo_texto else R.color.cnt_verde_texto
        )
        val colorPulso = ContextCompat.getColor(
            this, if (esAlertaRojoPastel) R.color.cnt_rojo_pulso else R.color.cnt_verde_whatsapp
        )

        cvCajaEstadoApn.setCardBackgroundColor(colorFondo)
        cvCajaEstadoApn.strokeColor = colorBorde
        tvDiagnosticoApn.setTextColor(colorTexto)
        tvDiagnosticoApn.text = mensaje
        viewPulsoAlerta.background = crearCirculo(colorPulso)

        tvBadgeEstadoGlobal.text = etiqueta
        tvBadgeEstadoGlobal.setTextColor(colorTexto)
        tvBadgeEstadoGlobal.background = crearPastilla(colorFondo, colorBorde, radioDp = 10)
    }

    private fun obtenerTecnologiaRed(tm: TelephonyManager): String {
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return "Requiere permiso"
        }
        return try {
            when (tm.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSDPA,
                TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS,
                TelephonyManager.NETWORK_TYPE_GSM -> "2G"
                else -> "Sin red de datos"
            }
        } catch (_: SecurityException) {
            "Permiso requerido"
        }
    }

    private fun obtenerEstadoDatosMoviles(tm: TelephonyManager, celularActivo: Boolean): Boolean {
        if (celularActivo) return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.READ_PHONE_STATE
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                tm.isDataEnabled
            } else {
                Settings.Global.getInt(contentResolver, "mobile_data", 0) == 1
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun obtenerCalidadSenal(tm: TelephonyManager): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                when (tm.signalStrength?.level ?: -1) {
                    4 -> "Excelente (4/4)"
                    3 -> "Buena (3/4)"
                    2 -> "Moderada (2/4)"
                    1 -> "Baja (1/4)"
                    0 -> "Sin señal (0/4)"
                    else -> "No disponible"
                }
            } else {
                "Estándar"
            }
        } catch (_: SecurityException) {
            "No disponible"
        }
    }

    private fun copiarTextoPortapapeles(etiqueta: String, texto: String, mostrarToast: Boolean) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(etiqueta, texto))
        if (mostrarToast) {
            Toast.makeText(this, "Copiado: $texto", Toast.LENGTH_SHORT).show()
        }
    }

    private fun abrirAjustesSeguros(accionPrincipal: String, accionRespaldo: String) {
        try {
            startActivity(Intent(accionPrincipal))
        } catch (_: Exception) {
            try {
                startActivity(Intent(accionRespaldo))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun abrirEnlaceExterno(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir el navegador", Toast.LENGTH_SHORT).show()
        }
    }

    private fun construirTextoReporte(): String {
        val hw = leerHardwareImeiYTac()
        val lineaImei = when {
            hw.imei1Completo.isNotEmpty() -> "\n• IMEI 1: ${hw.imei1Completo}"
            hw.tac1.isNotEmpty() -> "\n• TAC Equipo: ${hw.tac1}"
            else -> ""
        }
        return """
            DIAGNÓSTICO EXPRESS CNT EP
            • Equipo: ${tvModeloDispositivo.text}$lineaImei
            • Bandejas / Operador: ${tvOperador.text}
            • Estado SIM/eSIM: ${tvEstadoSim.text}
            • Tecnología: ${tvTecnologiaRed.text}
            • Datos Móviles: ${tvDatosMoviles.text} (${tvSubDatos.text})
            • Señal: ${tvCalidadSenal.text}
            • Conexión Activa: ${tvConexionActiva.text}
            • Diagnóstico APN: ${tvDiagnosticoApn.text}
        """.trimIndent()
    }

    private fun mostrarDialogoPrivacidad() {
        mostrarModalCorporativo(
            insignia = "TRANSPARENCIA Y SEGURIDAD • CNT EP",
            titulo = "Política de Privacidad",
            subtitulo = "Aplicación diseñada bajo cumplimiento estricto de políticas de Google Play Store:",
            icono = TipoIcono.ESCUDO,
            filasDatos = listOf(
                FilaDatoModal("Procesamiento 100% Local", "La lectura de SIM, eSIM, TAC y capturas de IMEI ocurre únicamente en tu teléfono.", esExito = true),
                FilaDatoModal("Cero Datos Invasivos", "No recopila ubicación GPS, contactos, llamadas ni sube imágenes a servidores externos."),
                FilaDatoModal("Conexiones Bajo Demanda", "El medidor de velocidad y el Asistente NEVA solo se activan cuando tú los abres.")
            ),
            botones = listOf(
                AccionModal("Visitar Portal Oficial CNT EP", EstiloBotonModal.SECUNDARIO_BORDE) {
                    abrirEnlaceExterno(URL_POLITICA_PRIVACIDAD)
                },
                AccionModal("Entendido", EstiloBotonModal.PRIMARIO_AZUL)
            )
        )
    }

    // ================= VELOCÍMETRO VECTORIAL EN CANVAS =================

    private inner class SpeedGaugeView(context: Context, private val modoOscuro: Boolean) : View(context) {
        private var mbpsActual = 0f
        private var mbpsAnimado = 0f
        private var etiquetaFase = "Listo para medir"
        private var modoSubida = false
        private var animadorAguja: ValueAnimator? = null

        private val rectArco = RectF()
        private val paintPista = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val paintProgreso = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val paintAguja = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val paintCentro = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val paintNumero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val paintSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val paintEscala = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        fun reiniciar() {
            animadorAguja?.cancel()
            mbpsActual = 0f
            mbpsAnimado = 0f
            etiquetaFase = "Listo para medir"
            modoSubida = false
            invalidate()
        }

        fun actualizarEstado(mbps: Float, fase: String, esSubida: Boolean) {
            mbpsActual = mbps.coerceAtLeast(0f)
            etiquetaFase = fase
            modoSubida = esSubida

            animadorAguja?.cancel()
            animadorAguja = ValueAnimator.ofFloat(mbpsAnimado, mbpsActual).apply {
                duration = 160L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    mbpsAnimado = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        private fun mbpsAProporcion(v: Float): Float {
            return when {
                v <= 0f -> 0f
                v <= 10f -> (v / 10f) * 0.30f
                v <= 50f -> 0.30f + ((v - 10f) / 40f) * 0.40f
                v <= 150f -> 0.70f + ((v - 50f) / 100f) * 0.30f
                else -> 1f
            }.coerceIn(0f, 1f)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val grosor = dpAPx(12).toFloat()
            val cx = w / 2f
            val cy = h * 0.60f
            val radio = min(w * 0.36f, h * 0.46f)

            rectArco.set(cx - radio, cy - radio, cx + radio, cy + radio)

            paintPista.strokeWidth = grosor
            paintPista.color = if (modoOscuro) Color.parseColor("#223554") else Color.parseColor("#CBD5E1")
            canvas.drawArc(rectArco, 150f, 240f, false, paintPista)

            val cInicio = if (modoSubida) Color.parseColor("#16A34A") else Color.parseColor("#00549F")
            val cFin = if (modoSubida) Color.parseColor("#4ADE80") else Color.parseColor("#38BDF8")
            paintProgreso.strokeWidth = grosor
            paintProgreso.shader = LinearGradient(
                rectArco.left, cy, rectArco.right, cy,
                cInicio, cFin, Shader.TileMode.CLAMP
            )

            val prop = mbpsAProporcion(mbpsAnimado)
            val barrido = 240f * prop
            if (barrido > 0.5f) {
                canvas.drawArc(rectArco, 150f, barrido, false, paintProgreso)
            }

            paintEscala.textSize = dpAPx(8).toFloat()
            paintEscala.color = if (modoOscuro) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            val marcas = listOf(0f to "0", 0.30f to "10", 0.70f to "50", 1.0f to "150+")
            for ((p, textoMarca) in marcas) {
                val angRad = Math.toRadians((150.0 + 240.0 * p))
                val rx = cx + (radio + dpAPx(15)) * cos(angRad).toFloat()
                val ry = cy + (radio + dpAPx(15)) * sin(angRad).toFloat() + dpAPx(3)
                canvas.drawText(textoMarca, rx, ry, paintEscala)
            }

            val angAguja = Math.toRadians((150.0 + barrido))
            val longitudAguja = radio - dpAPx(12)
            val ax = cx + longitudAguja * cos(angAguja).toFloat()
            val ay = cy + longitudAguja * sin(angAguja).toFloat()

            paintAguja.strokeWidth = dpAPx(3).toFloat()
            paintAguja.color = cFin
            canvas.drawLine(cx, cy, ax, ay, paintAguja)

            paintCentro.color = cFin
            canvas.drawCircle(cx, cy, dpAPx(5).toFloat(), paintCentro)

            paintNumero.textSize = dpAPx(21).toFloat()
            paintNumero.color = if (modoOscuro) Color.WHITE else Color.parseColor("#0F172A")
            canvas.drawText(String.format(Locale.US, "%.1f Mbps", mbpsAnimado), cx, cy + radio * 0.52f, paintNumero)

            paintSub.textSize = dpAPx(10).toFloat()
            paintSub.color = cFin
            canvas.drawText(etiquetaFase, cx, cy + radio * 0.76f, paintSub)
        }
    }

    // ================= DRAWABLE VECTORIAL EN RESOLUCIÓN INFINITA NATIVA =================

    private inner class IconoVectorialCntDrawable(
        private val tipo: TipoIcono,
        private val colorBase: Int
    ) : Drawable() {

        private val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorBase
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorBase
            style = Paint.Style.FILL
        }

        override fun getIntrinsicWidth(): Int = dpAPx(96)
        override fun getIntrinsicHeight(): Int = dpAPx(96)

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val lado = min(b.width(), b.height()).toFloat()
            val ox = b.left + (b.width() - lado) / 2f
            val oy = b.top + (b.height() - lado) / 2f
            val s = lado / 24f

            trazo.strokeWidth = 2.0f * s

            canvas.save()
            canvas.translate(ox, oy)

            when (tipo) {
                TipoIcono.SOL -> {
                    canvas.drawCircle(12f * s, 12f * s, 4.2f * s, trazo)
                    for (i in 0 until 8) {
                        val rad = Math.toRadians((i * 45).toDouble())
                        canvas.drawLine(
                            (12.0 + 7.0 * cos(rad)).toFloat() * s,
                            (12.0 + 7.0 * sin(rad)).toFloat() * s,
                            (12.0 + 9.6 * cos(rad)).toFloat() * s,
                            (12.0 + 9.6 * sin(rad)).toFloat() * s,
                            trazo
                        )
                    }
                }
                TipoIcono.LUNA -> {
                    val exterior = Path().apply { addCircle(12f * s, 12f * s, 7.2f * s, Path.Direction.CW) }
                    val recorte = Path().apply { addCircle(15.6f * s, 9.2f * s, 6.2f * s, Path.Direction.CW) }
                    exterior.op(recorte, Path.Op.DIFFERENCE)
                    canvas.drawPath(exterior, relleno)
                }
                TipoIcono.SYNC -> {
                    val caja = RectF(5f * s, 5f * s, 19f * s, 19f * s)
                    canvas.drawArc(caja, 200f, 135f, false, trazo)
                    canvas.drawArc(caja, 20f, 135f, false, trazo)
                    val f1 = Path().apply {
                        moveTo(18.6f * s, 5.4f * s); lineTo(18.6f * s, 9.4f * s); lineTo(14.6f * s, 9.4f * s)
                    }
                    val f2 = Path().apply {
                        moveTo(5.4f * s, 18.6f * s); lineTo(5.4f * s, 14.6f * s); lineTo(9.4f * s, 14.6f * s)
                    }
                    canvas.drawPath(f1, trazo)
                    canvas.drawPath(f2, trazo)
                }
                TipoIcono.APN -> {
                    canvas.drawLine(4f * s, 7f * s, 6.8f * s, 7f * s, trazo)
                    canvas.drawCircle(9f * s, 7f * s, 2.1f * s, trazo)
                    canvas.drawLine(11.2f * s, 7f * s, 20f * s, 7f * s, trazo)

                    canvas.drawLine(4f * s, 12f * s, 12.8f * s, 12f * s, trazo)
                    canvas.drawCircle(15f * s, 12f * s, 2.1f * s, trazo)
                    canvas.drawLine(17.2f * s, 12f * s, 20f * s, 12f * s, trazo)

                    canvas.drawLine(4f * s, 17f * s, 7.8f * s, 17f * s, trazo)
                    canvas.drawCircle(10f * s, 17f * s, 2.1f * s, trazo)
                    canvas.drawLine(12.2f * s, 17f * s, 20f * s, 17f * s, trazo)
                }
                TipoIcono.RED -> {
                    canvas.drawCircle(12f * s, 12.5f * s, 1.9f * s, relleno)
                    canvas.drawLine(12f * s, 14.5f * s, 9.5f * s, 20f * s, trazo)
                    canvas.drawLine(12f * s, 14.5f * s, 14.5f * s, 20f * s, trazo)

                    val arco1 = RectF(7f * s, 7.5f * s, 17f * s, 17.5f * s)
                    canvas.drawArc(arco1, 140f, 80f, false, trazo)
                    canvas.drawArc(arco1, -40f, 80f, false, trazo)

                    val arco2 = RectF(3.5f * s, 4f * s, 20.5f * s, 21f * s)
                    canvas.drawArc(arco2, 140f, 80f, false, trazo)
                    canvas.drawArc(arco2, -40f, 80f, false, trazo)
                }
                TipoIcono.ROBOT -> {
                    canvas.drawLine(12f * s, 3.2f * s, 12f * s, 6.2f * s, trazo)
                    canvas.drawCircle(12f * s, 2.6f * s, 1.4f * s, relleno)
                    val cabeza = RectF(4.8f * s, 6.5f * s, 19.2f * s, 19.5f * s)
                    canvas.drawRoundRect(cabeza, 4.2f * s, 4.2f * s, trazo)
                    canvas.drawLine(3.0f * s, 11.5f * s, 4.6f * s, 11.5f * s, trazo)
                    canvas.drawLine(19.4f * s, 11.5f * s, 21.0f * s, 11.5f * s, trazo)
                    canvas.drawCircle(9.3f * s, 12.0f * s, 1.5f * s, relleno)
                    canvas.drawCircle(14.7f * s, 12.0f * s, 1.5f * s, relleno)
                    val sonrisa = RectF(9.0f * s, 13.2f * s, 15.0f * s, 16.8f * s)
                    canvas.drawArc(sonrisa, 20f, 140f, false, trazo)
                }
                TipoIcono.TELEFONO -> {
                    val cuerpo = RectF(7f * s, 2.8f * s, 17f * s, 21.2f * s)
                    canvas.drawRoundRect(cuerpo, 2.2f * s, 2.2f * s, trazo)
                    canvas.drawLine(10.5f * s, 5.5f * s, 13.5f * s, 5.5f * s, trazo)
                    canvas.drawCircle(12f * s, 18.2f * s, 1.0f * s, relleno)
                }
                TipoIcono.VELOCIMETRO -> {
                    val arco = RectF(3.5f * s, 4.5f * s, 20.5f * s, 21.5f * s)
                    canvas.drawArc(arco, 150f, 240f, false, trazo)
                    canvas.drawCircle(12f * s, 13.5f * s, 1.8f * s, relleno)
                    canvas.drawLine(12f * s, 13.5f * s, 16.8f * s, 8.8f * s, trazo)
                }
                TipoIcono.ESCUDO -> {
                    val escudo = Path().apply {
                        moveTo(12f * s, 3f * s)
                        lineTo(19f * s, 6f * s)
                        lineTo(19f * s, 11.8f * s)
                        quadTo(19f * s, 17.8f * s, 12f * s, 21f * s)
                        quadTo(5f * s, 17.8f * s, 5f * s, 11.8f * s)
                        lineTo(5f * s, 6f * s)
                        close()
                    }
                    canvas.drawPath(escudo, trazo)
                    val visto = Path().apply {
                        moveTo(8.8f * s, 12.2f * s)
                        lineTo(11.1f * s, 14.5f * s)
                        lineTo(15.5f * s, 9.8f * s)
                    }
                    canvas.drawPath(visto, trazo)
                }
                TipoIcono.SIM -> {
                    val sim = Path().apply {
                        moveTo(6f * s, 3f * s)
                        lineTo(14.5f * s, 3f * s)
                        lineTo(18f * s, 6.5f * s)
                        lineTo(18f * s, 21f * s)
                        lineTo(6f * s, 21f * s)
                        close()
                    }
                    canvas.drawPath(sim, trazo)
                    canvas.drawRoundRect(RectF(9f * s, 11f * s, 15f * s, 17f * s), 1.2f * s, 1.2f * s, trazo)
                }
                TipoIcono.CHECK -> {
                    canvas.drawCircle(12f * s, 12f * s, 8.8f * s, trazo)
                    val chk = Path().apply {
                        moveTo(8.2f * s, 12.3f * s)
                        lineTo(10.9f * s, 15.0f * s)
                        lineTo(16.0f * s, 9.5f * s)
                    }
                    canvas.drawPath(chk, trazo)
                }
                TipoIcono.ALERTA -> {
                    canvas.drawCircle(12f * s, 12f * s, 8.8f * s, trazo)
                    canvas.drawLine(12f * s, 8f * s, 12f * s, 13f * s, trazo)
                    canvas.drawCircle(12f * s, 16.3f * s, 1.1f * s, relleno)
                }
                TipoIcono.CAMARA -> {
                    val cuerpoCam = RectF(3.5f * s, 6.5f * s, 20.5f * s, 19.5f * s)
                    canvas.drawRoundRect(cuerpoCam, 2.5f * s, 2.5f * s, trazo)
                    val visor = Path().apply {
                        moveTo(8f * s, 6.5f * s)
                        lineTo(9.6f * s, 4.2f * s)
                        lineTo(14.4f * s, 4.2f * s)
                        lineTo(16f * s, 6.5f * s)
                    }
                    canvas.drawPath(visor, trazo)
                    canvas.drawCircle(12f * s, 13f * s, 3.0f * s, trazo)
                }
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            trazo.alpha = alpha
            relleno.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            trazo.colorFilter = colorFilter
            relleno.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
