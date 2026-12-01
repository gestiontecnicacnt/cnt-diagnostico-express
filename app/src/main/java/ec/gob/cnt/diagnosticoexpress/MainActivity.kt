package ec.gob.cnt.diagnosticoexpress

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView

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

    private val handlerCortina = Handler(Looper.getMainLooper())
    private var cortinaFinalizada = false
    private var modoOscuroActivo = false

    private lateinit var rootContainer: FrameLayout
    private lateinit var panelPrincipal: ScrollView
    private lateinit var layoutCortina: LinearLayout
    private lateinit var cardLogoCortina: MaterialCardView
    private lateinit var tvTituloCortina: TextView
    private lateinit var tvSubtituloCortina: TextView

    private lateinit var cardModoClaro: MaterialCardView
    private lateinit var cardModoOscuro: MaterialCardView
    private lateinit var tvModoClaro: TextView
    private lateinit var tvModoOscuro: TextView

    private lateinit var cardContenedorAlerta: MaterialCardView
    private lateinit var cardContenedorResultados: MaterialCardView
    private lateinit var cardContenedorAcciones: MaterialCardView

    private lateinit var tvTituloContenedor1: TextView
    private lateinit var tvDescContenedor1: TextView
    private lateinit var tvTituloContenedor2: TextView
    private lateinit var tvDescContenedor2: TextView
    private lateinit var tvTituloContenedor3: TextView
    private lateinit var tvDescContenedor3: TextView

    private lateinit var tarjetasResultados: List<MaterialCardView>
    private lateinit var textosPrincipalesResultados: List<TextView>
    private lateinit var textosSecundariosResultados: List<TextView>
    private lateinit var tvPoliticaPrivacidad: TextView

    private lateinit var cvCajaEstadoApn: MaterialCardView
    private lateinit var tvDiagnosticoApn: TextView
    private lateinit var tvOperador: TextView
    private lateinit var tvEstadoSim: TextView
    private lateinit var tvTecnologiaRed: TextView
    private lateinit var tvDatosMoviles: TextView
    private lateinit var tvCalidadSenal: TextView
    private lateinit var tvConexionActiva: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        modoOscuroActivo = prefs.getBoolean(KEY_MODO_OSCURO, false)

        configurarMargenesSistema()
        inicializarVistas()
        aplicarTemaVisual()
        configurarAcciones()
        reproducirCortinaInicio()
    }

    override fun onRestart() {
        super.onRestart()
        // Al volver a abrir la app tras cerrarla o salir de ella, reinicia y muestra la cortina
        reproducirCortinaInicio()
    }

    override fun onResume() {
        super.onResume()
        if (cortinaFinalizada) {
            ejecutarDiagnostico()
        }
    }

    override fun onStop() {
        super.onStop()
        handlerCortina.removeCallbacksAndMessages(null)
        cortinaFinalizada = false
    }

    override fun onDestroy() {
        handlerCortina.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun configurarMargenesSistema() {
        val root = findViewById<View>(R.id.rootContainer)
        val encabezado = findViewById<LinearLayout>(R.id.layoutEncabezado)
        val contenido = findViewById<LinearLayout>(R.id.layoutContenido)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            encabezado.setPadding(
                dpAPx(18),
                barras.top + dpAPx(18),
                dpAPx(18),
                dpAPx(18)
            )
            contenido.setPadding(
                dpAPx(14),
                dpAPx(14),
                dpAPx(14),
                barras.bottom + dpAPx(16)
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
        layoutCortina = findViewById(R.id.layoutCortina)
        cardLogoCortina = findViewById(R.id.cardLogoCortina)
        tvTituloCortina = findViewById(R.id.tvTituloCortina)
        tvSubtituloCortina = findViewById(R.id.tvSubtituloCortina)

        cardModoClaro = findViewById(R.id.cardModoClaro)
        cardModoOscuro = findViewById(R.id.cardModoOscuro)
        tvModoClaro = findViewById(R.id.tvModoClaro)
        tvModoOscuro = findViewById(R.id.tvModoOscuro)

        cardContenedorAlerta = findViewById(R.id.cardContenedorAlerta)
        cardContenedorResultados = findViewById(R.id.cardContenedorResultados)
        cardContenedorAcciones = findViewById(R.id.cardContenedorAcciones)

        tvTituloContenedor1 = findViewById(R.id.tvTituloContenedor1)
        tvDescContenedor1 = findViewById(R.id.tvDescContenedor1)
        tvTituloContenedor2 = findViewById(R.id.tvTituloContenedor2)
        tvDescContenedor2 = findViewById(R.id.tvDescContenedor2)
        tvTituloContenedor3 = findViewById(R.id.tvTituloContenedor3)
        tvDescContenedor3 = findViewById(R.id.tvDescContenedor3)

        cvCajaEstadoApn = findViewById(R.id.cvCajaEstadoApn)
        tvDiagnosticoApn = findViewById(R.id.tvDiagnosticoApn)
        tvOperador = findViewById(R.id.tvOperador)
        tvEstadoSim = findViewById(R.id.tvEstadoSim)
        tvTecnologiaRed = findViewById(R.id.tvTecnologiaRed)
        tvDatosMoviles = findViewById(R.id.tvDatosMoviles)
        tvCalidadSenal = findViewById(R.id.tvCalidadSenal)
        tvConexionActiva = findViewById(R.id.tvConexionActiva)
        tvPoliticaPrivacidad = findViewById(R.id.tvPoliticaPrivacidad)

        tarjetasResultados = listOf(
            findViewById(R.id.cardItemOperador),
            findViewById(R.id.cardItemSim),
            findViewById(R.id.cardItemTecnologia),
            findViewById(R.id.cardItemDatos),
            findViewById(R.id.cardItemSenal),
            findViewById(R.id.cardItemConexion)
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

    private fun aplicarTemaVisual() {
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
                this, if (modoOscuroActivo) R.color.cnt_celeste_cian else R.color.cnt_azul_institucional
            )
        )

        if (modoOscuroActivo) {
            cardModoOscuro.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_blanco))
            tvModoOscuro.setTextColor(ContextCompat.getColor(this, R.color.cnt_azul_profundo))
            cardModoClaro.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_azul_profundo))
            tvModoClaro.setTextColor(ContextCompat.getColor(this, R.color.cnt_blanco))
        } else {
            cardModoClaro.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_blanco))
            tvModoClaro.setTextColor(ContextCompat.getColor(this, R.color.cnt_azul_profundo))
            cardModoOscuro.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_azul_profundo))
            tvModoOscuro.setTextColor(ContextCompat.getColor(this, R.color.cnt_blanco))
        }
    }

    private fun configurarAcciones() {
        cardModoClaro.setOnClickListener {
            modoOscuroActivo = false
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MODO_OSCURO, false).apply()
            aplicarTemaVisual()
            ejecutarDiagnostico()
        }

        cardModoOscuro.setOnClickListener {
            modoOscuroActivo = true
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MODO_OSCURO, true).apply()
            aplicarTemaVisual()
            ejecutarDiagnostico()
        }

        findViewById<MaterialCardView>(R.id.cardBtnActualizar).setOnClickListener {
            iniciarFlujoDiagnostico(forzarSolicitud = true)
            Toast.makeText(this, "Diagnóstico actualizado", Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialCardView>(R.id.cardBtnAbrirApn).setOnClickListener {
            copiarApnAlPortapapeles()
            abrirAjustesSeguros(
                Settings.ACTION_APN_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }

        findViewById<MaterialCardView>(R.id.cardBtnModoRed).setOnClickListener {
            copiarApnAlPortapapeles()
            abrirAjustesSeguros(
                Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS
            )
        }

        findViewById<MaterialCardView>(R.id.cardBtnEnviarWhatsapp).setOnClickListener {
            enviarReporteWhatsApp()
        }

        tvPoliticaPrivacidad.setOnClickListener {
            mostrarDialogoPrivacidad()
        }
    }

    private fun reproducirCortinaInicio() {
        handlerCortina.removeCallbacksAndMessages(null)
        cortinaFinalizada = false

        layoutCortina.visibility = View.VISIBLE
        layoutCortina.alpha = 1f
        layoutCortina.translationY = 0f

        cardLogoCortina.alpha = 0f
        cardLogoCortina.scaleX = 0.82f
        cardLogoCortina.scaleY = 0.82f
        tvTituloCortina.alpha = 0f
        tvSubtituloCortina.alpha = 0f

        cardLogoCortina.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(750L)
            .start()

        tvTituloCortina.animate()
            .alpha(1f)
            .setStartDelay(200L)
            .setDuration(550L)
            .start()

        tvSubtituloCortina.animate()
            .alpha(1f)
            .setStartDelay(300L)
            .setDuration(550L)
            .start()

        handlerCortina.postDelayed({
            val desplazamiento = if (layoutCortina.height > 0) -layoutCortina.height.toFloat() else -1200f
            layoutCortina.animate()
                .translationY(desplazamiento)
                .alpha(0f)
                .setDuration(500L)
                .withEndAction {
                    layoutCortina.visibility = View.GONE
                    cortinaFinalizada = true
                    iniciarFlujoDiagnostico(forzarSolicitud = false)
                }
                .start()
        }, 1650L)
    }

    private fun iniciarFlujoDiagnostico(forzarSolicitud: Boolean) {
        val tienePermiso = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (tienePermiso) {
            ejecutarDiagnostico()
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
                    ejecutarDiagnostico()
                }
                .show()
        } else {
            ejecutarDiagnostico()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS_CODE) {
            ejecutarDiagnostico()
        }
    }

    private fun ejecutarDiagnostico() {
        val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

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

        tvTecnologiaRed.text = obtenerTecnologiaRed(telephonyManager)

        val redActiva = connectivityManager.activeNetwork
        val capacidades = connectivityManager.getNetworkCapabilities(redActiva)
        val wifiActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val celularActivo = capacidades?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val internetCelularValidado = celularActivo &&
            capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val datosActivos = obtenerEstadoDatosMoviles(telephonyManager, celularActivo)
        tvDatosMoviles.text = if (datosActivos) "Activados" else "Desactivados"

        tvCalidadSenal.text = obtenerCalidadSenal(telephonyManager)

        tvConexionActiva.text = when {
            wifiActivo -> "Wi-Fi"
            celularActivo -> "Datos Móviles"
            else -> "Sin conexión"
        }

        // Cualquier configuración faltante o condición pendiente se resalta en rojo pastel
        when {
            !simLista -> actualizarCajaAlerta(
                "Falta configuración / SIM: No se detecta tarjeta SIM activa. Revisa la bandeja SIM del dispositivo.",
                esAlertaRojoPastel = true
            )
            !esCnt -> actualizarCajaAlerta(
                "Falta configuración de operador: La SIM detectada ($codigoOperador) no pertenece a CNT EP (74002).",
                esAlertaRojoPastel = true
            )
            !datosActivos -> actualizarCajaAlerta(
                "Falta activar Datos Móviles: Enciende los datos móviles en el teléfono para validar la red CNT.",
                esAlertaRojoPastel = true
            )
            wifiActivo -> actualizarCajaAlerta(
                "Configuración pendiente de prueba: Apaga el Wi-Fi y toca 'Actualizar Diagnóstico' para validar el APN.",
                esAlertaRojoPastel = true
            )
            internetCelularValidado -> actualizarCajaAlerta(
                "Configuración operativa: Sesión de datos activa correctamente en $APN_CNT.",
                esAlertaRojoPastel = false
            )
            else -> actualizarCajaAlerta(
                "Falta configurar APN: Datos activos sin salida a Internet. Toca 'Configurar' y pega $APN_CNT.",
                esAlertaRojoPastel = true
            )
        }
    }

    private fun actualizarCajaAlerta(mensaje: String, esAlertaRojoPastel: Boolean) {
        if (esAlertaRojoPastel) {
            cvCajaEstadoApn.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_rojo_pastel))
            cvCajaEstadoApn.strokeColor = ContextCompat.getColor(this, R.color.cnt_rojo_borde)
            tvDiagnosticoApn.setTextColor(ContextCompat.getColor(this, R.color.cnt_rojo_texto))
        } else {
            cvCajaEstadoApn.setCardBackgroundColor(ContextCompat.getColor(this, R.color.cnt_verde_suave))
            cvCajaEstadoApn.strokeColor = ContextCompat.getColor(this, R.color.cnt_verde_whatsapp)
            tvDiagnosticoApn.setTextColor(ContextCompat.getColor(this, R.color.cnt_verde_texto))
        }
        tvDiagnosticoApn.text = mensaje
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
}
