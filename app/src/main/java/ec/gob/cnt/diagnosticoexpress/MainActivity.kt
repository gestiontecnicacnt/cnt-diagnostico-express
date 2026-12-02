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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.card.MaterialCardView
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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
        private const val URL_ARCOTEL_MODELOS = "https://apc.arcotel.gob.ec/CERTIFICADOSHOMOLOGACION/"
        private const val URL_ARCOTEL_IMEI = "https://tucelularlegal.arcotel.gob.ec/"
        private const val URL_POLITICA_PRIVACIDAD = "https://www.cnt.gob.ec"
        private const val PREFS_NAME = "cnt_diagnostico_prefs"
        private const val KEY_AVISO_MOSTRADO = "aviso_permiso_mostrado"
        private const val KEY_MODO_OSCURO = "modo_oscuro_activo"
        private const val ARCHIVO_ROBOT_CACHE = "robot_cnt_oficial.png"
    }

    private enum class TipoIcono {
        SOL, LUNA, SYNC, APN, RED, ROBOT, TELEFONO, VELOCIMETRO, ESCUDO
    }

    private data class InfoBandejaSim(
        val subId: Int,
        val numeroBandeja: Int,
        val esEsim: Boolean,
        val operadora: String,
        val plmn: String,
        val esCnt: Boolean,
        val tieneDatosAsignados: Boolean
    )

    private val handlerUI = Handler(Looper.getMainLooper())
    private val ejecutorRed = Executors.newCachedThreadPool()
    private var cortinaFinalizada = false
    private var modoOscuroActivo = true
    private var listaBandejasDetectadas: List<InfoBandejaSim> = emptyList()
    private var ultimoResumenVelocidad: String = ""
    private var bitmapRobotCache: Bitmap? = null

    private var animPulsoHeader: ObjectAnimator? = null
    private var animPulsoAlerta: ObjectAnimator? = null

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
        configurarMargenesSistema()
        configurarFondosYVectoriales()
        cargarIconoRobotCnt()
        cargarTelemetriaDispositivo()
        aplicarTemaVisual(animado = false)
        configurarAccionesYResortes()
        reproducirCortinaInicio()
    }

    override fun onRestart() {
        super.onRestart()
        reproducirCortinaInicio()
    }

    override fun onResume() {
        super.onResume()
        if (cortinaFinalizada) {
            ejecutarDiagnostico(animarTarjetas = false)
            iniciarPulsosEnVivo()
        }
    }

    override fun onStop() {
        super.onStop()
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        cortinaFinalizada = false
    }

    override fun onDestroy() {
        handlerUI.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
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

    private fun configurarFondosYVectoriales() {
        val radioCurva = dpAPx(26).toFloat()
        val gradienteHeader = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ContextCompat.getColor(this, R.color.cnt_azul_noche),
                ContextCompat.getColor(this, R.color.cnt_azul_institucional),
                ContextCompat.getColor(this, R.color.cnt_celeste_cian)
            )
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radioCurva, radioCurva, radioCurva, radioCurva)
        }
        layoutEncabezado.background = gradienteHeader

        val gradienteCortina = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ContextCompat.getColor(this, R.color.cnt_azul_noche),
                ContextCompat.getColor(this, R.color.cnt_azul_profundo),
                ContextCompat.getColor(this, R.color.cnt_azul_institucional)
            )
        )
        layoutCortina.background = gradienteCortina

        viewPuntoEnVivoHeader.background = crearCirculo(
            ContextCompat.getColor(this, R.color.cnt_verde_brillante)
        )

        ivIconoDispositivo.setImageBitmap(crearIconoVectorial(TipoIcono.TELEFONO, Color.WHITE))
        ivIconoVelocidad.setImageBitmap(crearIconoVectorial(TipoIcono.VELOCIMETRO, Color.WHITE))
        ivIconoHomologacion.setImageBitmap(crearIconoVectorial(TipoIcono.ESCUDO, Color.WHITE))
        ivIconoActualizar.setImageBitmap(crearIconoVectorial(TipoIcono.SYNC, Color.WHITE))
        ivIconoApn.setImageBitmap(crearIconoVectorial(TipoIcono.APN, Color.WHITE))
        ivIconoRed.setImageBitmap(crearIconoVectorial(TipoIcono.RED, Color.WHITE))
        ivIconoRobot.setImageBitmap(crearIconoVectorial(TipoIcono.ROBOT, Color.WHITE))
    }

    private fun cargarIconoRobotCnt() {
        val archivoCache = File(filesDir, ARCHIVO_ROBOT_CACHE)
        if (archivoCache.exists()) {
            val bmpLocal = BitmapFactory.decodeFile(archivoCache.absolutePath)
            if (bmpLocal != null) {
                bitmapRobotCache = bmpLocal
                ivIconoRobot.setPadding(dpAPx(1), dpAPx(1), dpAPx(1), dpAPx(1))
                ivIconoRobot.setImageBitmap(bmpLocal)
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
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        FileOutputStream(archivoCache).use { it.write(bytes) }
                        bitmapRobotCache = bmp
                        handlerUI.post {
                            ivIconoRobot.setPadding(dpAPx(1), dpAPx(1), dpAPx(1), dpAPx(1))
                            ivIconoRobot.setImageBitmap(bmp)
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                // Mantiene el ícono vectorial del robot sin afectar el funcionamiento offline
            }
        }
    }

    private fun crearCirculo(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun crearPastilla(colorFondo: Int, colorBorde: Int, radioDp: Int = 10): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpAPx(radioDp).toFloat()
            setColor(colorFondo)
            setStroke(dpAPx(1), colorBorde)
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
        tvSubHomologacion.text = "${Build.MODEL.orEmpty().ifBlank { "Equipo" }} • ARCOTEL"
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
        ivIconoTema.setImageBitmap(crearIconoVectorial(iconoObjetivo, Color.WHITE))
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
            Toast.makeText(this, "Diagnóstico actualizado en tiempo real", Toast.LENGTH_SHORT).show()
        }

        cardBtnAbrirApn.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            mostrarAsistenteApnYSalir()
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
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(OvershootInterpolator(2.0f))
                        .start()
                }
            }
            false
        }
    }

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
            AlertDialog.Builder(this)
                .setTitle("Permiso de Bandejas SIM, eSIM y Red")
                .setMessage(
                    "CNT Configuración Express solicita permiso de solo lectura para identificar:\n\n" +
                    "• Bandeja 1, Bandeja 2 y perfiles eSIM activos.\n" +
                    "• Tecnología móvil (5G / 4G LTE / 3G) y línea asignada a datos.\n\n" +
                    "No se accede a IMEI, ubicación, llamadas ni contactos."
                )
                .setCancelable(false)
                .setPositiveButton("Permitir") { _, _ ->
                    prefs.edit().putBoolean(KEY_AVISO_MOSTRADO, true).apply()
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.READ_PHONE_STATE),
                        REQUEST_PERMISSIONS_CODE
                    )
                }
                .setNegativeButton("Ahora no") { _, _ ->
                    prefs.edit().putBoolean(KEY_AVISO_MOSTRADO, true).apply()
                    ejecutarDiagnostico(animarTarjetas = animarTarjetas)
                }
                .show()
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

    // ================= DIAGNÓSTICO INTEGRAL + DUAL SIM / eSIM =================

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
                tvSubOperador.text = "Dual activo • Toca para ver bandejas"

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
                tvSubOperador.text = if (unico.esEsim) "Perfil digital eSIM (Toca ver +)" else "Bandeja ${unico.numeroBandeja} activa (Toca ver +)"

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

        val redActiva = connectivityManager.activeNetwork
        val capacidades = connectivityManager.getNetworkCapabilities(redActiva)
        val wifiActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val celularActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val internetCelularValidado = celularActivo &&
            capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val datosActivos = obtenerEstadoDatosMoviles(tmParaLectura, celularActivo)
        tvDatosMoviles.text = if (datosActivos) "Activados" else "Desactivados"
        tvSubDatos.text = when {
            !datosActivos -> "Interruptor apagado"
            datosEnOtraOperadora && chipDatos != null -> "Usando ${acortarOperadora(chipDatos.operadora)}"
            chipDatos != null && chipDatos.esEsim -> "Activos en eSIM CNT"
            chipDatos != null -> "Activos en Bandeja ${chipDatos.numeroBandeja}"
            else -> "Estado del interruptor"
        }

        val senal = obtenerCalidadSenal(tmParaLectura)
        tvCalidadSenal.text = senal

        tvConexionActiva.text = when {
            wifiActivo -> "Wi-Fi"
            celularActivo -> "Datos Móviles"
            else -> "Sin conexión"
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
                mensaje = "Datos Móviles apagados: Enciéndelos en tu teléfono para validar salida en red CNT.",
                etiqueta = "DATOS APAGADOS",
                esAlertaRojoPastel = true
            )
            wifiActivo -> actualizarCajaAlerta(
                mensaje = "Prueba pendiente: Apaga el Wi-Fi y toca 'Actualizar' para comprobar el APN $APN_CNT.",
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

    private fun mostrarDetalleBandejasSim() {
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val ranurasTotales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) tm.phoneCount else 1

        val detalle = if (listaBandejasDetectadas.isEmpty()) {
            "Capacidad detectada: $ranurasTotales bandeja(s).\n\n" +
            "• Línea principal: ${tvOperador.text}\n" +
            "• Estado: ${tvEstadoSim.text}\n\n" +
            "Nota: Concede el permiso de lectura telefónica tocando 'Actualizar' para detallar Bandeja 1, Bandeja 2 y perfiles eSIM."
        } else {
            val sb = StringBuilder()
            sb.append("Ranuras soportadas por el equipo: $ranurasTotales\n\n")
            listaBandejasDetectadas.forEach { b ->
                val formatoChip = if (b.esEsim) "Perfil Digital eSIM" else "Chip SIM Físico"
                val marcaDatos = if (b.tieneDatosAsignados) "✓ LÍNEA DE DATOS ACTUAL" else "Línea secundaria (Voz/SMS)"
                val plmnTexto = if (b.plmn.isNotBlank()) b.plmn else "Estándar"
                sb.append("• Bandeja ${b.numeroBandeja} ($formatoChip)\n")
                sb.append("   Operadora: ${b.operadora} (PLMN: $plmnTexto)\n")
                sb.append("   Rol: $marcaDatos\n\n")
            }
            if (ranurasTotales >= 2 && listaBandejasDetectadas.size == 1) {
                val ocupada = listaBandejasDetectadas[0].numeroBandeja
                val libre = if (ocupada == 1) 2 else 1
                sb.append("• Bandeja $libre: Vacía o desactivada.")
            }
            sb.toString().trim()
        }

        AlertDialog.Builder(this)
            .setTitle("Estado de Bandejas SIM y eSIM")
            .setMessage(detalle)
            .setPositiveButton("Entendido", null)
            .setNeutralButton("Ajustes de SIMs") { _, _ ->
                abrirAjustesSeguros(
                    Settings.ACTION_DATA_ROAMING_SETTINGS,
                    Settings.ACTION_WIRELESS_SETTINGS
                )
            }
            .show()
    }

    // ================= CONFIGURACIÓN ASISTIDA APN (SIM FÍSICA Y eSIM) =================

    private fun mostrarAsistenteApnYSalir() {
        copiarTextoPortapapeles("APN CNT", APN_CNT, mostrarToast = false)

        val chipCnt = listaBandejasDetectadas.firstOrNull { it.esCnt }
        val lineaObjetivo = when {
            chipCnt == null -> "tu línea CNT (SIM física o eSIM)"
            chipCnt.esEsim -> "tu perfil eSIM CNT (Bandeja ${chipCnt.numeroBandeja})"
            else -> "Bandeja ${chipCnt.numeroBandeja} — CNT (${chipCnt.operadora})"
        }

        val mensaje =
            "Se copió automáticamente el APN oficial al portapapeles:\n" +
            "» $APN_CNT\n\n" +
            "Por seguridad de Android, el sistema solicita confirmar el punto de acceso manualmente (válido para SIM física y eSIM):\n\n" +
            "1. Verifica estar ubicado en $lineaObjetivo.\n" +
            "2. Toca el botón (+) o 'Añadir nuevo APN'.\n" +
            "3. En Nombre escribe: CNT EP\n" +
            "4. En APN pega: $APN_CNT\n" +
            "5. Pulsa el menú (⋮) → Guardar y marca el círculo junto a CNT EP."

        AlertDialog.Builder(this)
            .setTitle("Configurar APN CNT (SIM / eSIM)")
            .setMessage(mensaje)
            .setPositiveButton("Abrir Ajustes APN") { _, _ ->
                abrirAjustesApnConSubId(chipCnt?.subId)
            }
            .setNeutralButton("Copiar APN otra vez") { _, _ ->
                copiarTextoPortapapeles("APN CNT", APN_CNT, mostrarToast = true)
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
            abrirAjustesSeguros(
                Settings.ACTION_DATA_ROAMING_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS
            )
        }
    }

    // ================= REFRESCAR RED (ALTERNATIVA OFICIAL A REINICIO) =================

    private fun mostrarModalRefrescarRed() {
        val mensaje =
            "Elige la acción de red que deseas aplicar en tu equipo:\n\n" +
            "• Refrescar Antena (Modo Avión): Enciende Modo Avión por 10 segundos y apágalo. Esto reinicia la sesión de tu SIM/eSIM en la radiobase CNT sin apagar el celular.\n\n" +
            "• Selector 5G / 4G / 3G: Abre la configuración de tipo de red preferida y operadores."

        AlertDialog.Builder(this)
            .setTitle("Refrescar Red y Modo Móvil")
            .setMessage(mensaje)
            .setPositiveButton("Modo Avión (Refrescar)") { _, _ ->
                Toast.makeText(
                    this,
                    "Activa Modo Avión 10 segundos y vuelve a desactivarlo",
                    Toast.LENGTH_LONG
                ).show()
                abrirAjustesSeguros(
                    Settings.ACTION_AIRPLANE_MODE_SETTINGS,
                    Settings.ACTION_WIRELESS_SETTINGS
                )
            }
            .setNeutralButton("Modo 5G / 4G / 3G") { _, _ ->
                abrirAjustesSeguros(
                    Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
                    Settings.ACTION_DATA_ROAMING_SETTINGS
                )
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    // ================= VERIFICADOR DE HOMOLOGACIÓN ARCOTEL =================

    private fun mostrarModalHomologacionArcotel() {
        val marca = Build.BRAND.orEmpty().replaceFirstChar { it.uppercase() }.ifBlank { "No disponible" }
        val fabricante = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val codigoModelo = Build.MODEL.orEmpty().ifBlank { "Desconocido" }
        val soporteEsim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)
        ) {
            "Compatible con eSIM"
        } else {
            "SIM Física estándar"
        }

        val info =
            "Datos técnicos detectados en el hardware:\n" +
            "• Marca / Fabricante: $marca ($fabricante)\n" +
            "• Modelo técnico comercial: $codigoModelo\n" +
            "• Formato soportado: $soporteEsim\n\n" +
            "Para verificar la homologación oficial en Ecuador ante ARCOTEL:\n" +
            "1. Consulta por Modelo Técnico ($codigoModelo copiado al portapapeles).\n" +
            "2. O marca *#06# para visualizar tu IMEI y validarlo en Tu Celular Legal."

        copiarTextoPortapapeles("Modelo Equipo", codigoModelo, mostrarToast = false)

        AlertDialog.Builder(this)
            .setTitle("Homologación de Equipo • ARCOTEL")
            .setMessage(info)
            .setPositiveButton("Validar IMEI (ARCOTEL)") { _, _ ->
                abrirEnlaceExterno(URL_ARCOTEL_IMEI)
            }
            .setNeutralButton("Marcar *#06#") { _, _ ->
                try {
                    val intentDial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode("*#06#")}"))
                    startActivity(intentDial)
                } catch (_: Exception) {
                    Toast.makeText(this, "Abre el teléfono y digita *#06#", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Por Modelo") { _, _ ->
                Toast.makeText(this, "Modelo copiado: $codigoModelo", Toast.LENGTH_SHORT).show()
                abrirEnlaceExterno(URL_ARCOTEL_MODELOS)
            }
            .show()
    }

    // ================= MEDIDOR DE VELOCIDAD INTEGRADO EN LA APP =================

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
        val colorAzul = ContextCompat.getColor(this, R.color.cnt_azul_institucional)

        val contenedorRaiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpAPx(18), dpAPx(16), dpAPx(18), dpAPx(16))
            background = crearPastilla(colorSuperficie, colorBorde, radioDp = 20)
        }

        val tvTitulo = TextView(this).apply {
            text = "MEDIDOR DE VELOCIDAD • CNT EP"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorCian)
            gravity = Gravity.CENTER
        }
        val tvRedActual = TextView(this).apply {
            text = "Conexión evaluada: ${tvConexionActiva.text} (${tvTecnologiaRed.text})"
            textSize = 11f
            setTextColor(colorSubtexto)
            gravity = Gravity.CENTER
            setPadding(0, dpAPx(2), 0, dpAPx(8))
        }

        val vistaVelocimetro = SpeedGaugeView(this, esOscuro).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpAPx(195)
            )
        }

        val filaMetricas = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpAPx(8) }
        }

        fun crearCajaMetrica(etiqueta: String): Pair<LinearLayout, TextView> {
            val tvValor = TextView(this).apply {
                text = "--"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorTexto)
                gravity = Gravity.CENTER
            }
            val tvLbl = TextView(this).apply {
                text = etiqueta
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(colorCian)
                gravity = Gravity.CENTER
            }
            val caja = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dpAPx(6), dpAPx(8), dpAPx(6), dpAPx(8))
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

        val tvVeredicto = TextView(this).apply {
            text = "Presiona 'Iniciar Medición' para evaluar tu enlace actual."
            textSize = 11f
            setTextColor(colorSubtexto)
            gravity = Gravity.CENTER
            setPadding(dpAPx(8), dpAPx(10), dpAPx(8), dpAPx(10))
        }

        val filaBotones = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }

        val btnCerrar = TextView(this).apply {
            text = "Cerrar"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTexto)
            gravity = Gravity.CENTER
            setPadding(dpAPx(12), dpAPx(11), dpAPx(12), dpAPx(11))
            background = crearPastilla(colorCaja, colorBorde, radioDp = 12)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpAPx(5)
            }
        }

        val btnIniciar = TextView(this).apply {
            text = "Iniciar Medición"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dpAPx(12), dpAPx(11), dpAPx(12), dpAPx(11))
            background = crearPastilla(colorAzul, colorCian, radioDp = 12)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dpAPx(5)
            }
        }

        filaBotones.addView(btnCerrar)
        filaBotones.addView(btnIniciar)

        contenedorRaiz.addView(tvTitulo)
        contenedorRaiz.addView(tvRedActual)
        contenedorRaiz.addView(vistaVelocimetro)
        contenedorRaiz.addView(filaMetricas)
        contenedorRaiz.addView(tvVeredicto)
        contenedorRaiz.addView(filaBotones)

        dialogo.setContentView(contenedorRaiz)
        dialogo.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogo.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val cancelado = AtomicBoolean(false)
        val ejecutando = AtomicBoolean(false)

        fun lanzarPruebaVelocidad() {
            if (ejecutando.getAndSet(true)) return
            cancelado.set(false)
            btnIniciar.text = "Midiendo..."
            btnIniciar.alpha = 0.65f
            tvPingValor.text = "..."
            tvBajadaValor.text = "..."
            tvSubidaValor.text = "..."
            tvVeredicto.text = "Conectando con servidor de prueba..."
            vistaVelocimetro.actualizarEstado(0f, "Midiendo Ping...", esSubida = false)

            ejecutorRed.execute {
                val pingMs = medirLatenciaMs(cancelado)
                if (cancelado.get()) return@execute

                handlerUI.post {
                    tvPingValor.text = if (pingMs > 0) "$pingMs ms" else "N/D"
                    vistaVelocimetro.actualizarEstado(0f, "Midiendo Bajada...", esSubida = false)
                    tvVeredicto.text = "Descargando paquetes de prueba..."
                }

                val bajadaMbps = medirDescargaMbps(cancelado) { mbpsVivo ->
                    handlerUI.post {
                        vistaVelocimetro.actualizarEstado(mbpsVivo, "Bajada en vivo", esSubida = false)
                        tvBajadaValor.text = String.format(Locale.US, "%.1f", mbpsVivo)
                    }
                }
                if (cancelado.get()) return@execute

                handlerUI.post {
                    tvBajadaValor.text = String.format(Locale.US, "%.1f", bajadaMbps)
                    vistaVelocimetro.actualizarEstado(0f, "Midiendo Subida...", esSubida = true)
                    tvVeredicto.text = "Evaluando capacidad de subida..."
                }

                val subidaMbps = medirSubidaMbps(cancelado) { mbpsVivo ->
                    handlerUI.post {
                        vistaVelocimetro.actualizarEstado(mbpsVivo, "Subida en vivo", esSubida = true)
                        tvSubidaValor.text = String.format(Locale.US, "%.1f", mbpsVivo)
                    }
                }
                if (cancelado.get()) return@execute

                handlerUI.post {
                    ejecutando.set(false)
                    btnIniciar.text = "Repetir Test"
                    btnIniciar.alpha = 1f
                    tvSubidaValor.text = String.format(Locale.US, "%.1f", subidaMbps)
                    vistaVelocimetro.actualizarEstado(bajadaMbps, "Test finalizado", esSubida = false)

                    if (bajadaMbps <= 0.05f && pingMs <= 0) {
                        tvVeredicto.text = "Sin acceso a Internet. Revisa tus datos móviles o configura el APN."
                    } else {
                        val resumenCorto = String.format(
                            Locale.US, "↓ %.1f • ↑ %.1f Mbps (%d ms)",
                            bajadaMbps, subidaMbps, pingMs.coerceAtLeast(1)
                        )
                        ultimoResumenVelocidad = resumenCorto
                        tvSubVelocidad.text = resumenCorto

                        tvVeredicto.text = when {
                            bajadaMbps >= 25f -> "Calidad Excelente: Apta para video 4K, videollamadas y juegos en línea."
                            bajadaMbps >= 8f -> "Calidad Buena: Navegación fluida, redes sociales y video HD."
                            bajadaMbps >= 2f -> "Calidad Moderada: Apta para mensajería, correo y navegación web."
                            else -> "Velocidad Baja: Verifica cobertura en zona o usa 'Refrescar Red'."
                        }
                    }
                }
            }
        }

        btnIniciar.setOnClickListener { lanzarPruebaVelocidad() }
        btnCerrar.setOnClickListener {
            cancelado.set(true)
            dialogo.dismiss()
        }
        dialogo.setOnDismissListener { cancelado.set(true) }

        dialogo.show()
        lanzarPruebaVelocidad()
    }

    private fun medirLatenciaMs(cancelado: AtomicBoolean): Int {
        val urls = listOf(
            "https://speed.cloudflare.com/__down?bytes=0",
            "https://connectivitycheck.gstatic.com/generate_204"
        )
        for (endpoint in urls) {
            val muestras = mutableListOf<Long>()
            repeat(3) {
                if (cancelado.get()) return -1
                try {
                    val inicio = SystemClock.elapsedRealtime()
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 3500
                        readTimeout = 3500
                        useCaches = false
                    }
                    val code = conn.responseCode
                    val duracion = SystemClock.elapsedRealtime() - inicio
                    conn.disconnect()
                    if (code in 200..399) {
                        muestras.add(duracion)
                    }
                } catch (_: Exception) {
                }
            }
            if (muestras.isNotEmpty()) {
                return muestras.minOrNull()?.toInt() ?: muestras.first().toInt()
            }
        }
        return -1
    }

    private fun medirDescargaMbps(
        cancelado: AtomicBoolean,
        onProgreso: (Float) -> Unit
    ): Float {
        val urlsPrueba = listOf(
            "https://speed.cloudflare.com/__down?bytes=12000000",
            "https://proof.ovh.net/files/10Mb.dat"
        )
        for (endpoint in urlsPrueba) {
            if (cancelado.get()) return 0f
            var totalBytes = 0L
            var inicioLectura = 0L
            try {
                val conn = (URL("$endpoint${if (endpoint.contains("?")) "&" else "?"}t=${System.currentTimeMillis()}")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    useCaches = false
                    setRequestProperty("Accept-Encoding", "identity")
                }
                if (conn.responseCode in 200..299) {
                    val buffer = ByteArray(16384)
                    inicioLectura = SystemClock.elapsedRealtime()
                    var ultimoReporte = inicioLectura
                    conn.inputStream.use { input ->
                        while (!cancelado.get()) {
                            val leidos = input.read(buffer)
                            if (leidos <= 0) break
                            totalBytes += leidos
                            val ahora = SystemClock.elapsedRealtime()
                            val transcurridoMs = (ahora - inicioLectura).coerceAtLeast(1L)
                            if (ahora - ultimoReporte >= 110L) {
                                val mbps = (totalBytes * 8f) / (transcurridoMs * 1000f)
                                onProgreso(mbps)
                                ultimoReporte = ahora
                            }
                            if (transcurridoMs >= 4200L) break
                        }
                    }
                    conn.disconnect()
                    val duracionTotal = (SystemClock.elapsedRealtime() - inicioLectura).coerceAtLeast(1L)
                    if (totalBytes > 32768L) {
                        return (totalBytes * 8f) / (duracionTotal * 1000f)
                    }
                } else {
                    conn.disconnect()
                }
            } catch (_: Exception) {
            }
        }
        return 0f
    }

    private fun medirSubidaMbps(
        cancelado: AtomicBoolean,
        onProgreso: (Float) -> Unit
    ): Float {
        var totalEnviado = 0L
        try {
            val conn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 5000
                useCaches = false
                setChunkedStreamingMode(16384)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            val bloque = ByteArray(16384) { 0x5A.toByte() }
            val inicio = SystemClock.elapsedRealtime()
            var ultimoReporte = inicio
            conn.outputStream.use { out ->
                while (!cancelado.get() && totalEnviado < 4_500_000L) {
                    out.write(bloque)
                    out.flush()
                    totalEnviado += bloque.size
                    val ahora = SystemClock.elapsedRealtime()
                    val transcurridoMs = (ahora - inicio).coerceAtLeast(1L)
                    if (ahora - ultimoReporte >= 120L) {
                        val mbps = (totalEnviado * 8f) / (transcurridoMs * 1000f)
                        onProgreso(mbps)
                        ultimoReporte = ahora
                    }
                    if (transcurridoMs >= 3200L) break
                }
            }
            val _codigo = conn.responseCode
            conn.disconnect()
            val totalMs = (SystemClock.elapsedRealtime() - inicio).coerceAtLeast(1L)
            if (totalEnviado > 0L) {
                return (totalEnviado * 8f) / (totalMs * 1000f)
            }
        } catch (_: Exception) {
        }
        return 0f
    }

    // ================= CHATBOT ASISTENTE VIRTUAL NEVA INTEGRADO =================

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirChatbotNevaIntegrado() {
        val resumenTecnico = construirTextoReporte()
        copiarTextoPortapapeles("Diagnóstico CNT", resumenTecnico, mostrarToast = false)

        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val hayRed = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        if (!hayRed) {
            AlertDialog.Builder(this)
                .setTitle("Sin conexión para abrir Bot NEVA")
                .setMessage(
                    "En este momento tu teléfono no tiene salida a Internet para conectar con el Asistente Virtual NEVA.\n\n" +
                    "• Si estás usando datos móviles, toca primero 'Configurar APN / eSIM' o 'Refrescar Red'.\n" +
                    "• O conéctate a una red Wi-Fi para iniciar el chat."
                )
                .setPositiveButton("Configurar APN") { _, _ -> mostrarAsistenteApnYSalir() }
                .setNegativeButton("Cerrar", null)
                .show()
            return
        }

        val dialogoChat = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar)
        dialogoChat.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_oscuro_fondo))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val barraSuperior = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_azul_institucional))
            setPadding(dpAPx(12), dpAPx(10), dpAPx(12), dpAPx(10))
        }

        val iconoHeader = ImageView(this).apply {
            val bmp = bitmapRobotCache ?: crearIconoVectorial(TipoIcono.ROBOT, Color.WHITE)
            setImageBitmap(bmp)
            layoutParams = LinearLayout.LayoutParams(dpAPx(30), dpAPx(30)).apply {
                marginEnd = dpAPx(8)
            }
        }

        val colTitulos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvNombreBot = TextView(this).apply {
            text = "Asistente Virtual NEVA"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val tvSubBot = TextView(this).apply {
            text = "Atención 24/7 • Diagnóstico copiado listo para pegar"
            textSize = 10f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_celeste_suave))
        }
        colTitulos.addView(tvNombreBot)
        colTitulos.addView(tvSubBot)

        val btnPortalWeb = TextView(this).apply {
            text = "cnt.com.ec"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dpAPx(9), dpAPx(5), dpAPx(9), dpAPx(5))
            background = crearPastilla(
                ContextCompat.getColor(this@MainActivity, R.color.cnt_azul_profundo),
                ContextCompat.getColor(this@MainActivity, R.color.cnt_celeste_cian),
                radioDp = 10
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dpAPx(8) }
            setOnClickListener { abrirEnlaceExterno(URL_PORTAL_CNT) }
        }

        val btnCerrarChat = TextView(this).apply {
            text = "✕"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dpAPx(10), dpAPx(4), dpAPx(10), dpAPx(4))
            background = crearPastilla(
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_fondo),
                ContextCompat.getColor(this@MainActivity, R.color.cnt_cristal_borde),
                radioDp = 12
            )
        }

        barraSuperior.addView(iconoHeader)
        barraSuperior.addView(colTitulos)
        barraSuperior.addView(btnPortalWeb)
        barraSuperior.addView(btnCerrarChat)

        val barraProgreso = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpAPx(3))
        }

        val webView = WebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.cnt_oscuro_fondo))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
        }

        val scriptLimpiezaWidget = """
            (function() {
              try {
                document.body.style.backgroundColor = '#08101E';
                document.documentElement.style.backgroundColor = '#08101E';
                var bloques = document.querySelectorAll('div, section, article');
                for (var i = 0; i < bloques.length; i++) {
                  var el = bloques[i];
                  var txt = (el.innerText || '');
                  if (txt.indexOf('Entorno de Prueba en Vivo') !== -1 &&
                      txt.indexOf('Hola, soy tu asistente') === -1 &&
                      !el.querySelector('iframe') &&
                      !el.querySelector('input') &&
                      !el.querySelector('textarea') &&
                      el.children.length <= 6) {
                    el.style.opacity = '0';
                    el.style.pointerEvents = 'none';
                  }
                }
                var campo = document.querySelector('input[placeholder*="consulta"], textarea[placeholder*="consulta"]');
                if (!campo) {
                  var botIcon = document.querySelector('.cipher-robot-img, img[alt*="Robot"], img[src*="robot"]');
                  if (botIcon) {
                    botIcon.click();
                    if (botIcon.parentElement) botIcon.parentElement.click();
                  }
                }
              } catch(e) {}
            })();
        """.trimIndent()

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                barraProgreso.progress = newProgress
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
                view?.evaluateJavascript(scriptLimpiezaWidget, null)
                handlerUI.postDelayed({ view?.evaluateJavascript(scriptLimpiezaWidget, null) }, 650L)
                handlerUI.postDelayed({ view?.evaluateJavascript(scriptLimpiezaWidget, null) }, 1400L)
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(contenedor) { _, insets ->
            val barras = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            barraSuperior.setPadding(dpAPx(12), barras.top + dpAPx(8), dpAPx(12), dpAPx(10))
            contenedor.setPadding(0, 0, 0, barras.bottom)
            insets
        }

        contenedor.addView(barraSuperior)
        contenedor.addView(barraProgreso)
        contenedor.addView(webView)

        dialogoChat.setContentView(contenedor)
        dialogoChat.window?.apply {
            clearFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            )
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            statusBarColor = ContextCompat.getColor(this@MainActivity, R.color.cnt_azul_noche)
        }

        btnCerrarChat.setOnClickListener { dialogoChat.dismiss() }
        dialogoChat.setOnDismissListener {
            webView.stopLoading()
            webView.destroy()
        }

        dialogoChat.show()
        webView.requestFocus(View.FOCUS_DOWN)
        webView.loadUrl(URL_CHATBOT_NEVA)
    }

    // ================= FUNCIONES AUXILIARES DE SISTEMA =================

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
        tvBadgeEstadoGlobal.background = crearPastilla(colorFondo, colorBorde)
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
            Toast.makeText(this, "No se pudo abrir el enlace solicitado", Toast.LENGTH_SHORT).show()
        }
    }

    private fun construirTextoReporte(): String {
        val lineaVel = if (ultimoResumenVelocidad.isNotBlank()) "\n• Velocidad medida: $ultimoResumenVelocidad" else ""
        return """
            DIAGNÓSTICO EXPRESS CNT EP
            • Equipo: ${tvModeloDispositivo.text}
            • Bandejas / Operador: ${tvOperador.text}
            • Estado SIM/eSIM: ${tvEstadoSim.text}
            • Tecnología: ${tvTecnologiaRed.text}
            • Datos Móviles: ${tvDatosMoviles.text} (${tvSubDatos.text})
            • Señal: ${tvCalidadSenal.text}
            • Conexión Activa: ${tvConexionActiva.text}$lineaVel
            • Diagnóstico APN: ${tvDiagnosticoApn.text}
        """.trimIndent()
    }

    private fun mostrarDialogoPrivacidad() {
        AlertDialog.Builder(this)
            .setTitle("Política de Privacidad y Seguridad")
            .setMessage(
                "CNT Configuración Express cumple las políticas de seguridad de Google Play:\n\n" +
                "• No extrae IMEI, números telefónicos, contactos ni ubicación.\n" +
                "• El diagnóstico de SIM, eSIM y red ocurre localmente en el equipo.\n" +
                "• El medidor de velocidad y el Asistente Virtual NEVA se ejecutan solo bajo solicitud directa del usuario."
            )
            .setPositiveButton("Entendido", null)
            .setNeutralButton("Portal CNT EP") { _, _ -> abrirEnlaceExterno(URL_POLITICA_PRIVACIDAD) }
            .show()
    }

    // ================= VELOCÍMETRO PERSONALIZADO EN CANVAS =================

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
        private val paintCentro = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val paintNumero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val paintSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        private val paintEscala = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        fun actualizarEstado(mbps: Float, fase: String, esSubida: Boolean) {
            mbpsActual = mbps.coerceAtLeast(0f)
            etiquetaFase = fase
            modoSubida = esSubida

            animadorAguja?.cancel()
            animadorAguja = ValueAnimator.ofFloat(mbpsAnimado, mbpsActual).apply {
                duration = 200L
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

            val grosor = dpAPx(13).toFloat()
            val cx = w / 2f
            val cy = h * 0.60f
            val radio = min(w * 0.38f, h * 0.46f)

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

            // Marcas de escala (0, 10, 50, 150+)
            paintEscala.textSize = dpAPx(9).toFloat()
            paintEscala.color = if (modoOscuro) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            val marcas = listOf(0f to "0", 0.30f to "10", 0.70f to "50", 1.0f to "150+")
            for ((p, textoMarca) in marcas) {
                val angRad = Math.toRadians((150.0 + 240.0 * p))
                val rx = cx + (radio + dpAPx(16)) * cos(angRad).toFloat()
                val ry = cy + (radio + dpAPx(16)) * sin(angRad).toFloat() + dpAPx(3)
                canvas.drawText(textoMarca, rx, ry, paintEscala)
            }

            // Aguja indicadora
            val angAguja = Math.toRadians((150.0 + barrido))
            val longitudAguja = radio - dpAPx(14)
            val ax = cx + longitudAguja * cos(angAguja).toFloat()
            val ay = cy + longitudAguja * sin(angAguja).toFloat()

            paintAguja.strokeWidth = dpAPx(3).toFloat()
            paintAguja.color = cFin
            canvas.drawLine(cx, cy, ax, ay, paintAguja)

            paintCentro.color = cFin
            canvas.drawCircle(cx, cy, dpAPx(6).toFloat(), paintCentro)

            // Lectura central en Mbps
            paintNumero.textSize = dpAPx(24).toFloat()
            paintNumero.color = if (modoOscuro) Color.WHITE else Color.parseColor("#0F172A")
            val textoVelocidad = String.format(Locale.US, "%.1f Mbps", mbpsAnimado)
            canvas.drawText(textoVelocidad, cx, cy + radio * 0.52f, paintNumero)

            paintSub.textSize = dpAPx(11).toFloat()
            paintSub.color = cFin
            canvas.drawText(etiquetaFase, cx, cy + radio * 0.76f, paintSub)
        }
    }

    // ================= ICONOS VECTORIALES DE ALTA DEFINICIÓN =================

    private fun crearIconoVectorial(tipo: TipoIcono, color: Int): Bitmap {
        val px = dpAPx(26).coerceAtLeast(52)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = px / 24f

        val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * s
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }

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
                // Antena superior
                canvas.drawLine(12f * s, 3.2f * s, 12f * s, 6.2f * s, trazo)
                canvas.drawCircle(12f * s, 2.6f * s, 1.4f * s, relleno)
                // Cabeza redondeada del robot NEVA
                val cabeza = RectF(4.8f * s, 6.5f * s, 19.2f * s, 19.5f * s)
                canvas.drawRoundRect(cabeza, 4.2f * s, 4.2f * s, trazo)
                // Orejas laterales
                canvas.drawLine(3.0f * s, 11.5f * s, 4.6f * s, 11.5f * s, trazo)
                canvas.drawLine(19.4f * s, 11.5f * s, 21.0f * s, 11.5f * s, trazo)
                // Ojos luminosos y sonrisa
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
        }
        return bmp
    }
}
