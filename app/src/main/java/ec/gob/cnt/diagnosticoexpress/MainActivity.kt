package ec.gob.cnt.diagnosticoexpress

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 1001
        private const val APN_CNT = "internet.cnt.net.ec"
        // Reemplaza con el número oficial de WhatsApp SAC (593 + número sin el 0 inicial)
        private const val NUMERO_WHATSAPP_SAC = "593999999999"
        private const val URL_POLITICA_PRIVACIDAD = "https://www.cnt.gob.ec"
        private const val PREFS_NAME = "cnt_diagnostico_prefs"
        private const val KEY_AVISO_MOSTRADO = "aviso_permiso_mostrado"
        private const val KEY_MODO_OSCURO = "modo_oscuro_activo"
    }

    private enum class TipoIcono { SOL, LUNA, SYNC, APN, RED, ENVIAR, TELEFONO }

    private val handlerCortina = Handler(Looper.getMainLooper())
    private var cortinaFinalizada = false
    private var modoOscuroActivo = true

    private var animPulsoHeader: ObjectAnimator? = null
    private var animPulsoAlerta: ObjectAnimator? = null

    private lateinit var rootContainer: FrameLayout
    private lateinit var panelPrincipal: LinearLayout
    private lateinit var layoutEncabezado: LinearLayout
    private lateinit var layoutContenido: LinearLayout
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
    private lateinit var tvEstadoSim: TextView
    private lateinit var tvTecnologiaRed: TextView
    private lateinit var tvDatosMoviles: TextView
    private lateinit var tvCalidadSenal: TextView
    private lateinit var tvConexionActiva: TextView

    private lateinit var cardBtnActualizar: MaterialCardView
    private lateinit var cardBtnAbrirApn: MaterialCardView
    private lateinit var cardBtnModoRed: MaterialCardView
    private lateinit var cardBtnEnviarWhatsapp: MaterialCardView

    private lateinit var ivIconoActualizar: ImageView
    private lateinit var ivIconoApn: ImageView
    private lateinit var ivIconoRed: ImageView
    private lateinit var ivIconoEnviar: ImageView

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
        handlerCortina.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        cortinaFinalizada = false
    }

    override fun onDestroy() {
        handlerCortina.removeCallbacksAndMessages(null)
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
                dpAPx(18),
                barras.top + dpAPx(12),
                dpAPx(18),
                dpAPx(30)
            )
            layoutContenido.setPadding(
                dpAPx(12),
                0,
                dpAPx(12),
                barras.bottom + dpAPx(6)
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
        tvEstadoSim = findViewById(R.id.tvEstadoSim)
        tvTecnologiaRed = findViewById(R.id.tvTecnologiaRed)
        tvDatosMoviles = findViewById(R.id.tvDatosMoviles)
        tvCalidadSenal = findViewById(R.id.tvCalidadSenal)
        tvConexionActiva = findViewById(R.id.tvConexionActiva)

        cardBtnActualizar = findViewById(R.id.cardBtnActualizar)
        cardBtnAbrirApn = findViewById(R.id.cardBtnAbrirApn)
        cardBtnModoRed = findViewById(R.id.cardBtnModoRed)
        cardBtnEnviarWhatsapp = findViewById(R.id.cardBtnEnviarWhatsapp)

        ivIconoActualizar = findViewById(R.id.ivIconoActualizar)
        ivIconoApn = findViewById(R.id.ivIconoApn)
        ivIconoRed = findViewById(R.id.ivIconoRed)
        ivIconoEnviar = findViewById(R.id.ivIconoEnviar)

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
            findViewById(R.id.tvSubOperador),
            findViewById(R.id.tvSubSim),
            findViewById(R.id.tvSubTecnologia),
            findViewById(R.id.tvSubDatos),
            findViewById(R.id.tvSubSenal),
            findViewById(R.id.tvSubConexion)
        )
    }

    private fun configurarFondosYVectoriales() {
        val radioCurva = dpAPx(28).toFloat()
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
        ivIconoActualizar.setImageBitmap(crearIconoVectorial(TipoIcono.SYNC, Color.WHITE))
        ivIconoApn.setImageBitmap(crearIconoVectorial(TipoIcono.APN, Color.WHITE))
        ivIconoRed.setImageBitmap(crearIconoVectorial(TipoIcono.RED, Color.WHITE))
        ivIconoEnviar.setImageBitmap(crearIconoVectorial(TipoIcono.ENVIAR, Color.WHITE))
    }

    private fun crearCirculo(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun crearPastilla(colorFondo: Int, colorBorde: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpAPx(10).toFloat()
            setColor(colorFondo)
            setStroke(dpAPx(1), colorBorde)
        }
    }

    private fun cargarTelemetriaDispositivo() {
        val fabricante = Build.MANUFACTURER.orEmpty().trim()
        val modelo = Build.MODEL.orEmpty().trim()
        val nombreEquipo = when {
            modelo.startsWith(fabricante, ignoreCase = true) -> modelo
            fabricante.isNotBlank() -> "${fabricante.replaceFirstChar { it.uppercase() }} $modelo"
            else -> modelo.ifBlank { "Dispositivo Android" }
        }
        tvModeloDispositivo.text = "$nombreEquipo • Android ${Build.VERSION.RELEASE}"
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

        // En Modo Oscuro muestra el Sol (tocar para ir a Claro); en Modo Claro muestra la Luna
        val iconoObjetivo = if (modoOscuroActivo) TipoIcono.SOL else TipoIcono.LUNA
        ivIconoTema.setImageBitmap(crearIconoVectorial(iconoObjetivo, Color.WHITE))
    }

    private fun configurarAccionesYResortes() {
        instalarEfectoResorte(cardToggleTema)
        instalarEfectoResorte(cardBtnActualizar)
        instalarEfectoResorte(cardBtnAbrirApn)
        instalarEfectoResorte(cardBtnModoRed)
        instalarEfectoResorte(cardBtnEnviarWhatsapp)

        cardToggleTema.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            modoOscuroActivo = !modoOscuroActivo
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MODO_OSCURO, modoOscuroActivo).apply()

            ivIconoTema.animate().rotationBy(180f).setDuration(320L).start()
            aplicarTemaVisual(animado = true)
            ejecutarDiagnostico(animarTarjetas = false)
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
            copiarApnAlPortapapeles()
            abrirAjustesSeguros(
                Settings.ACTION_APN_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }

        cardBtnModoRed.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            copiarApnAlPortapapeles()
            abrirAjustesSeguros(
                Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }

        cardBtnEnviarWhatsapp.setOnClickListener { vista ->
            vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            enviarReporteWhatsApp()
        }

        tvPoliticaPrivacidad.setOnClickListener {
            mostrarDialogoPrivacidad()
        }
    }

    private fun instalarEfectoResorte(vista: View) {
        vista.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(0.93f)
                        .scaleY(0.93f)
                        .setDuration(90L)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(OvershootInterpolator(2.2f))
                        .start()
                }
            }
            false
        }
    }

    private fun reproducirCortinaInicio() {
        handlerCortina.removeCallbacksAndMessages(null)
        detenerPulsosEnVivo()
        cortinaFinalizada = false

        // Prepara contenedores para entrada en cascada
        listOf(cardTelemetriaEquipo, cardContenedorAlerta, cardContenedorResultados, cardContenedorAcciones).forEach {
            it.alpha = 0f
            it.translationY = dpAPx(18).toFloat()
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
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(700L)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        tvTituloCortina.animate()
            .alpha(1f)
            .setStartDelay(180L)
            .setDuration(500L)
            .start()

        tvSubtituloCortina.animate()
            .alpha(1f)
            .setStartDelay(260L)
            .setDuration(500L)
            .start()

        cardBarraCarga.animate()
            .alpha(1f)
            .setStartDelay(300L)
            .setDuration(300L)
            .withStartAction {
                viewProgresoCortina.pivotX = 0f
                viewProgresoCortina.animate()
                    .scaleX(1f)
                    .setDuration(1300L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()

        handlerCortina.postDelayed({
            val desplazamiento = if (layoutCortina.height > 0) -layoutCortina.height.toFloat() else -1500f
            layoutCortina.animate()
                .translationY(desplazamiento)
                .alpha(0f)
                .setDuration(480L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    layoutCortina.visibility = View.GONE
                    cortinaFinalizada = true
                    animarEntradaCascada()
                    iniciarPulsosEnVivo()
                    iniciarFlujoDiagnostico(forzarSolicitud = false, animarTarjetas = false)
                }
                .start()
        }, 1700L)
    }

    private fun animarEntradaCascada() {
        val bloques = listOf(
            cardTelemetriaEquipo,
            cardContenedorAlerta,
            cardContenedorResultados,
            cardContenedorAcciones
        )
        bloques.forEachIndexed { indice, vista ->
            vista.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(indice * 65L)
                .setDuration(320L)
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
                .setTitle("Permiso de Estado de Red")
                .setMessage(
                    "CNT Configuración Express solicita permiso de solo lectura para identificar la tecnología móvil " +
                    "(5G / 4G LTE / 3G) y el estado de datos.\n\n" +
                    "No se accede a ubicación, llamadas, contactos ni se envían datos sin tu confirmación."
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

    private fun ejecutarDiagnostico(animarTarjetas: Boolean) {
        val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        val horaActual = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        tvEstadoEscaneoHeader.text = "EN VIVO • $horaActual"

        val nombreOperador = telephonyManager.networkOperatorName.orEmpty().ifBlank { "No detectado" }
        val codigoOperador = telephonyManager.simOperator.orEmpty()
            .ifBlank { telephonyManager.networkOperator.orEmpty() }
        val esCnt = codigoOperador == "74002" || nombreOperador.contains("CNT", ignoreCase = true)

        tvOperador.text = if (codigoOperador.isNotBlank()) {
            "$nombreOperador ($codigoOperador)"
        } else {
            nombreOperador
        }

        val simLista = telephonyManager.simState == TelephonyManager.SIM_STATE_READY
        tvEstadoSim.text = when (telephonyManager.simState) {
            TelephonyManager.SIM_STATE_READY -> "Activa / Lista"
            TelephonyManager.SIM_STATE_ABSENT -> "Sin tarjeta SIM"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "Requiere PIN"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "Requiere PUK"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Bloqueada"
            else -> "No disponible"
        }

        val tecnologia = obtenerTecnologiaRed(telephonyManager)
        tvTecnologiaRed.text = tecnologia

        val redActiva = connectivityManager.activeNetwork
        val capacidades = connectivityManager.getNetworkCapabilities(redActiva)
        val wifiActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val celularActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val internetCelularValidado = celularActivo &&
            capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val datosActivos = obtenerEstadoDatosMoviles(telephonyManager, celularActivo)
        tvDatosMoviles.text = if (datosActivos) "Activados" else "Desactivados"

        val senal = obtenerCalidadSenal(telephonyManager)
        tvCalidadSenal.text = senal

        tvConexionActiva.text = when {
            wifiActivo -> "Wi-Fi"
            celularActivo -> "Datos Móviles"
            else -> "Sin conexión"
        }

        // Resalta sutilmente el borde de cualquier tarjeta individual con parámetro faltante
        val bordeNormal = ContextCompat.getColor(
            this, if (modoOscuroActivo) R.color.cnt_oscuro_borde else R.color.cnt_borde_tarjeta
        )
        val bordeAlerta = ContextCompat.getColor(this, R.color.cnt_rojo_borde)

        cardItemOperador.strokeColor = if (esCnt) bordeNormal else bordeAlerta
        cardItemSim.strokeColor = if (simLista) bordeNormal else bordeAlerta
        cardItemTecnologia.strokeColor = if (tecnologia.contains("Sin") || tecnologia.contains("Requiere")) bordeAlerta else bordeNormal
        cardItemDatos.strokeColor = if (datosActivos) bordeNormal else bordeAlerta
        cardItemSenal.strokeColor = if (senal.startsWith("Sin")) bordeAlerta else bordeNormal
        cardItemConexion.strokeColor = if (!wifiActivo && !celularActivo) bordeAlerta else bordeNormal

        when {
            !simLista -> actualizarCajaAlerta(
                mensaje = "Falta configuración / SIM: No se detecta tarjeta SIM activa. Revisa la bandeja SIM del dispositivo.",
                etiqueta = "REVISAR SIM",
                esAlertaRojoPastel = true
            )
            !esCnt -> actualizarCajaAlerta(
                mensaje = "Falta configuración de operador: La SIM detectada ($codigoOperador) no pertenece a CNT EP (74002).",
                etiqueta = "OTRA RED",
                esAlertaRojoPastel = true
            )
            !datosActivos -> actualizarCajaAlerta(
                mensaje = "Falta activar Datos Móviles: Enciende los datos móviles en el teléfono para validar la red CNT.",
                etiqueta = "DATOS APAGADOS",
                esAlertaRojoPastel = true
            )
            wifiActivo -> actualizarCajaAlerta(
                mensaje = "Configuración pendiente de prueba: Apaga el Wi-Fi y toca 'Actualizar' para validar el APN.",
                etiqueta = "APAGAR WI-FI",
                esAlertaRojoPastel = true
            )
            internetCelularValidado -> actualizarCajaAlerta(
                mensaje = "Configuración operativa: Sesión de datos activa correctamente en $APN_CNT.",
                etiqueta = "OPERATIVO",
                esAlertaRojoPastel = false
            )
            else -> actualizarCajaAlerta(
                mensaje = "Falta configurar APN: Datos activos sin salida a Internet. Toca 'Configurar' y pega $APN_CNT.",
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
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(i * 35L)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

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
        } catch (e: SecurityException) {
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
        } catch (e: Exception) {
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
        } catch (e: SecurityException) {
            "No disponible"
        }
    }

    private fun copiarApnAlPortapapeles() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("APN CNT", APN_CNT)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(
            this,
            "APN copiado al portapapeles: $APN_CNT",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun abrirAjustesSeguros(accionPrincipal: String, accionRespaldo: String) {
        try {
            startActivity(Intent(accionPrincipal))
        } catch (e: Exception) {
            try {
                startActivity(Intent(accionRespaldo))
            } catch (ex: Exception) {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
        }
    }

    private fun mostrarDialogoPrivacidad() {
        AlertDialog.Builder(this)
            .setTitle("Política de Privacidad y Seguridad")
            .setMessage(
                "CNT Configuración Express realiza diagnósticos técnicos locales en tu dispositivo.\n\n" +
                "• No recolecta ni envía datos personales a servidores externos.\n" +
                "• No solicita ubicación ni accede a llamadas o contactos.\n" +
                "• El reporte a SAC se abre solo cuando el usuario presiona 'Enviar'."
            )
            .setPositiveButton("Entendido", null)
            .setNeutralButton("Sitio Oficial CNT") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL_POLITICA_PRIVACIDAD)))
                } catch (e: Exception) {
                    Toast.makeText(this, "No se pudo abrir el navegador", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun enviarReporteWhatsApp() {
        val reporte = """
            *REPORTE DIAGNÓSTICO EXPRESS - CNT EP*
            • *Equipo:* ${tvModeloDispositivo.text}
            • *Operador:* ${tvOperador.text}
            • *Estado SIM:* ${tvEstadoSim.text}
            • *Tecnología:* ${tvTecnologiaRed.text}
            • *Datos Móviles:* ${tvDatosMoviles.text}
            • *Señal:* ${tvCalidadSenal.text}
            • *Conexión Activa:* ${tvConexionActiva.text}
            • *Diagnóstico APN:* ${tvDiagnosticoApn.text}
        """.trimIndent()

        val url = "https://wa.me/$NUMERO_WHATSAPP_SAC?text=${Uri.encode(reporte)}"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo abrir WhatsApp en este dispositivo", Toast.LENGTH_SHORT).show()
        }
    }

    // Generador vectorial nativo en alta resolución (evita dependencias y archivos extra)
    private fun crearIconoVectorial(tipo: TipoIcono, color: Int): Bitmap {
        val px = dpAPx(24).coerceAtLeast(48)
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
                    val x1 = (12.0 + 7.0 * cos(rad)).toFloat() * s
                    val y1 = (12.0 + 7.0 * sin(rad)).toFloat() * s
                    val x2 = (12.0 + 9.6 * cos(rad)).toFloat() * s
                    val y2 = (12.0 + 9.6 * sin(rad)).toFloat() * s
                    canvas.drawLine(x1, y1, x2, y2, trazo)
                }
            }
            TipoIcono.LUNA -> {
                val exterior = Path().apply {
                    addCircle(12f * s, 12f * s, 7.2f * s, Path.Direction.CW)
                }
                val recorte = Path().apply {
                    addCircle(15.6f * s, 9.2f * s, 6.2f * s, Path.Direction.CW)
                }
                exterior.op(recorte, Path.Op.DIFFERENCE)
                canvas.drawPath(exterior, relleno)
            }
            TipoIcono.SYNC -> {
                val caja = RectF(5f * s, 5f * s, 19f * s, 19f * s)
                canvas.drawArc(caja, 200f, 135f, false, trazo)
                canvas.drawArc(caja, 20f, 135f, false, trazo)
                val flechaSup = Path().apply {
                    moveTo(18.6f * s, 5.4f * s)
                    lineTo(18.6f * s, 9.4f * s)
                    lineTo(14.6f * s, 9.4f * s)
                }
                val flechaInf = Path().apply {
                    moveTo(5.4f * s, 18.6f * s)
                    lineTo(5.4f * s, 14.6f * s)
                    lineTo(9.4f * s, 14.6f * s)
                }
                canvas.drawPath(flechaSup, trazo)
                canvas.drawPath(flechaInf, trazo)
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

                val arcoInterno = RectF(7f * s, 7.5f * s, 17f * s, 17.5f * s)
                canvas.drawArc(arcoInterno, 140f, 80f, false, trazo)
                canvas.drawArc(arcoInterno, -40f, 80f, false, trazo)

                val arcoExterno = RectF(3.5f * s, 4f * s, 20.5f * s, 21f * s)
                canvas.drawArc(arcoExterno, 140f, 80f, false, trazo)
                canvas.drawArc(arcoExterno, -40f, 80f, false, trazo)
            }
            TipoIcono.ENVIAR -> {
                val avion = Path().apply {
                    moveTo(21f * s, 3f * s)
                    lineTo(14f * s, 21f * s)
                    lineTo(10.2f * s, 13.8f * s)
                    lineTo(3f * s, 10f * s)
                    close()
                }
                canvas.drawPath(avion, trazo)
                canvas.drawLine(21f * s, 3f * s, 10.2f * s, 13.8f * s, trazo)
            }
            TipoIcono.TELEFONO -> {
                val cuerpo = RectF(7f * s, 2.8f * s, 17f * s, 21.2f * s)
                canvas.drawRoundRect(cuerpo, 2.2f * s, 2.2f * s, trazo)
                canvas.drawLine(10.5f * s, 5.5f * s, 13.5f * s, 5.5f * s, trazo)
                canvas.drawCircle(12f * s, 18.2f * s, 1.0f * s, relleno)
            }
        }
        return bmp
    }
}
