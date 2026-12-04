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
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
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
        private const val URL_PORTAL_CNT = "https://www.cnt.com.ec/"
        private const val URL_ROBOT_PNG = "https://ia.cnt.gob.ec/assets/robot/robot.png"
        private const val URL_ARCOTEL_IMEI_PRIMARIA = "https://www.tucelularlegal.info/"
        private const val URL_ARCOTEL_IMEI_RESPALDO = "https://tucelularlegal.arcotel.gob.ec/"
        private const val URL_ARCOTEL_HOMOLOGACION = "https://www.arcotel.gob.ec/homologacion/"
        private const val URL_POLITICA_PRIVACIDAD = "https://www.cnt.gob.ec"
        private const val PREFS_NAME = "cnt_diagnostico_prefs"
        private const val KEY_AVISO_MOSTRADO = "aviso_permiso_mostrado"
        private const val KEY_MODO_OSCURO = "modo_oscuro_activo"
        private const val ARCHIVO_ROBOT_CACHE = "robot_cnt_hd.png"
        private const val SUBTITULO_VELOCIDAD_LIMPIO = "Ping • Bajada • Subida"
    }

    private enum class TipoIcono {
        SOL, LUNA, SYNC, APN, RED, ROBOT, TELEFONO, VELOCIMETRO, ESCUDO, SIM, CHECK, ALERTA, ESCANER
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

    private data class InfoHardwareImei(
        val imeisCompletos: List<String>,
        val tacsPorBandeja: List<Pair<Int, String>>
    )

    private val handlerUI = Handler(Looper.getMainLooper())
    private val ejecutorRed = Executors.newCachedThreadPool()
    private var cortinaFinalizada = false
    private var modoOscuroActivo = true
    private var retornoFlujoInternoActivo = false
    private var esperandoCopiaImeiAjustes = false

    private var listaBandejasDetectadas: List<InfoBandejaSim> = emptyList()
    private var imeisExtraidosSesion: List<String> = emptyList()
    private var ultimoImeiSeleccionado: String = ""
    private var dialogoHomologacionActivo: Dialog? = null
    private var campoImeiModalActivo: EditText? = null
    private var bitmapRobotCache: Bitmap? = null

    private var animPulsoHeader: ObjectAnimator? = null
    private var animPulsoAlerta: ObjectAnimator? = null

    // Selector nativo de imágenes sin requerir permisos de galería (100% Google Play Policy)
    private val selectorCapturaImei = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        procesarImagenCapturaImei(uri)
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
    private lateinit var tvDatosMoviles: TextView
    private lateinit var tvSubDatos: TextView
    private lateinit var tvCalidadSenal: TextView
    private lateinit var tvConexionActiva: TextView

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
        reproducirCortinaInicio()
    }

    override fun onRestart() {
        super.onRestart()
        if (retornoFlujoInternoActivo) {
            retornoFlujoInternoActivo = false
            cortinaFinalizada = true
            layoutCortina.visibility = View.GONE
            iniciarPulsosEnVivo()
            ejecutarDiagnostico(animarTarjetas = false)
        } else {
            reproducirCortinaInicio()
        }
    }

    override fun onResume() {
        super.onResume()
        tvSubVelocidad.text = SUBTITULO_VELOCIDAD_LIMPIO
        if (cortinaFinalizada) {
            ejecutarDiagnostico(animarTarjetas = false)
            iniciarPulsosEnVivo()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && cortinaFinalizada) {
            verificarAutoCapturaImeiPortapapeles()
        }
    }

    override fun onStop() {
        super.onStop()
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        if (!retornoFlujoInternoActivo) {
            cortinaFinalizada = false
        }
    }

    override fun onDestroy() {
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        if (dialogoHomologacionActivo?.isShowing == true) {
            dialogoHomologacionActivo?.dismiss()
        }
        super.onDestroy()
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
        tvDatosMoviles = findViewById(R.id.tvDatosMoviles)
        tvSubDatos = findViewById(R.id.tvSubDatos)
        tvCalidadSenal = findViewById(R.id.tvCalidadSenal)
        tvConexionActiva = findViewById(R.id.tvConexionActiva)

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
            findViewById(R.id.tvSubTecnologia),
            tvSubDatos,
            findViewById(R.id.tvSubSenal),
            findViewById(R.id.tvSubConexion)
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

    private fun crearPastilla(
        colorFondo: Int,
        colorBorde: Int,
        radioDp: Int = 12,
        grosorBordeDp: Int = 1
    ): GradientDrawable {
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
            fabricante.isNotBlank() -> "${fabricante.replaceFirstChar { it.uppercase() }}$modelo"
            else -> modelo.ifBlank { "Dispositivo Android" }
        }
    }

    private fun cargarTelemetriaDispositivo() {
        val equipo = obtenerNombreComercialEquipo()
        tvModeloDispositivo.text = "$equipo • Android ${Build.VERSION.RELEASE}"
        tvSubHomologacion.text = "${Build.MODEL.orEmpty().ifBlank { "Equipo" }} • TAC / IMEI"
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
            cardItemOperador, cardItemSim,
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

    // ================= MOTOR UNIFICADO DE VENTANAS MODALES CORPORATIVAS =================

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
        colTitulos.addView(TextView(this).apply {
            text = insignia.uppercase(Locale.getDefault())
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.07f
            setTextColor(if (esOscuro) colorCianBrillante else colorAzul)
        })
        colTitulos.addView(TextView(this).apply {
            text = titulo
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTexto)
        })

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
            cuerpoModal.addView(TextView(this).apply {
                text = subtitulo
                textSize = 12f
                setTextColor(colorSubtexto)
                setLineSpacing(0f, 1.18f)
                setPadding(0, 0, 0, dpAPx(8))
            })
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
            itemCard.addView(TextView(this).apply {
                text = fila.etiqueta.uppercase(Locale.getDefault())
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorEtiqueta)
            })
            itemCard.addView(TextView(this).apply {
                text = fila.valor
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorVal)
                setPadding(0, dpAPx(2), 0, 0)
            })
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
                filaPaso.addView(TextView(this).apply {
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
                })
                filaPaso.addView(TextView(this).apply {
                    text = textoPaso
                    textSize = 11.5f
                    setTextColor(colorTexto)
                    setLineSpacing(0f, 1.15f)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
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
                textSize = 12.2f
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
                subtitulo = "Autoriza el acceso de solo lectura para identificar tus líneas activas, código TAC y tecnología móvil:",
                icono = TipoIcono.SIM,
                cancelable = false,
                filasDatos = listOf(
                    FilaDatoModal("Bandejas y eSIM", "Identifica Bandeja 1, Bandeja 2, eSIM y código TAC de radio"),
                    FilaDatoModal("Estado de Red", "Detecta tecnología 5G / 4G LTE / 3G y línea de datos"),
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

    private fun leerBandejasSimActivas(tmDefault: TelephonyManager): List<Info
