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
import android.widget.LinearLayout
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
    }

    private val handlerCortina = Handler(Looper.getMainLooper())
    private var cortinaFinalizada = false

    private lateinit var layoutCortina: LinearLayout
    private lateinit var cardLogoCortina: MaterialCardView
    private lateinit var tvTituloCortina: TextView
    private lateinit var tvSubtituloCortina: TextView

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

        configurarMargenesSistema()
        inicializarVistas()
        configurarAccionesTarjetas()

        if (savedInstanceState == null) {
            animarCortinaInicio()
        } else {
            layoutCortina.visibility = View.GONE
            cortinaFinalizada = true
            iniciarFlujoDiagnostico(forzarSolicitud = false)
        }
    }

    override fun onResume() {
        super.onResume()
        if (cortinaFinalizada) {
            ejecutarDiagnostico()
        }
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
                dpAPx(20),
                barras.top + dpAPx(20),
                dpAPx(20),
                dpAPx(20)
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
        layoutCortina = findViewById(R.id.layoutCortina)
        cardLogoCortina = findViewById(R.id.cardLogoCortina)
        tvTituloCortina = findViewById(R.id.tvTituloCortina)
        tvSubtituloCortina = findViewById(R.id.tvSubtituloCortina)

        cvCajaEstadoApn = findViewById(R.id.cvCajaEstadoApn)
        tvDiagnosticoApn = findViewById(R.id.tvDiagnosticoApn)
        tvOperador = findViewById(R.id.tvOperador)
        tvEstadoSim = findViewById(R.id.tvEstadoSim)
        tvTecnologiaRed = findViewById(R.id.tvTecnologiaRed)
        tvDatosMoviles = findViewById(R.id.tvDatosMoviles)
        tvCalidadSenal = findViewById(R.id.tvCalidadSenal)
        tvConexionActiva = findViewById(R.id.tvConexionActiva)
    }

    private fun configurarAccionesTarjetas() {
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

        findViewById<TextView>(R.id.tvPoliticaPrivacidad).setOnClickListener {
            mostrarDialogoPrivacidad()
        }
    }

    private fun animarCortinaInicio() {
        cardLogoCortina.scaleX = 0.8f
        cardLogoCortina.scaleY = 0.8f

        cardLogoCortina.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(850L)
            .start()

        tvTituloCortina.animate()
            .alpha(1f)
            .setStartDelay(250L)
            .setDuration(600L)
            .start()

        tvSubtituloCortina.animate()
            .alpha(1f)
            .setStartDelay(350L)
            .setDuration(600L)
            .start()

        handlerCortina.postDelayed({
            val altura = if (layoutCortina.height > 0) -layoutCortina.height.toFloat() else -1200f
            layoutCortina.animate()
                .translationY(altura)
                .alpha(0f)
                .setDuration(550L)
                .withEndAction {
                    layoutCortina.visibility = View.GONE
                    cortinaFinalizada = true
                    iniciarFlujoDiagnostico(forzarSolicitud = false)
                }
                .start()
        }, 1850L)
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
                .setTitle("Uso de Permiso de Red")
                .setMessage(
                    "Para mostrar la tecnología móvil conectada (5G / 4G LTE / 3G) y el estado de datos, " +
                    "CNT Configuración Express necesita permiso de solo lectura sobre el estado de red.\n\n" +
                    "Esta aplicación no lee llamadas, contactos, ubicación ni envía información sin tu acción."
                )
                .setCancelable(false)
                .setPositiveButton("Continuar") { _, _ ->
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

        when {
            !simLista -> actualizarCajaApn(
                "No se detecta una tarjeta SIM activa. Verifica la bandeja SIM del equipo.",
                R.color.cnt_error_fondo,
                R.color.cnt_error_texto
            )
            !esCnt -> actualizarCajaApn(
                "La SIM detectada ($codigoOperador) no corresponde a la red CNT EP (74002).",
                R.color.cnt_error_fondo,
                R.color.cnt_error_texto
            )
            !datosActivos -> actualizarCajaApn(
                "Tus datos móviles están apagados. Enciéndelos para validar el APN de CNT.",
                R.color.cnt_alerta_fondo,
                R.color.cnt_alerta_texto
            )
            wifiActivo -> actualizarCajaApn(
                "Apaga temporalmente el Wi-Fi y toca 'Actualizar' para comprobar el APN móvil.",
                R.color.cnt_alerta_fondo,
                R.color.cnt_alerta_texto
            )
            internetCelularValidado -> actualizarCajaApn(
                "APN operativo. Sesión de datos móvil activa correctamente en $APN_CNT.",
                R.color.cnt_verde_suave,
                R.color.cnt_verde_texto
            )
            else -> actualizarCajaApn(
                "Requiere revisión de APN: Datos activos sin salida a Internet. Toca 'Configurar' y pega $APN_CNT.",
                R.color.cnt_error_fondo,
                R.color.cnt_error_texto
            )
        }
    }

    private fun actualizarCajaApn(mensaje: String, colorFondoRes: Int, colorTextoRes: Int) {
        val colorFondo = ContextCompat.getColor(this, colorFondoRes)
        val colorTexto = ContextCompat.getColor(this, colorTextoRes)
        cvCajaEstadoApn.setCardBackgroundColor(colorFondo)
        cvCajaEstadoApn.strokeColor = colorTexto
        tvDiagnosticoApn.setTextColor(colorTexto)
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
                "CNT Configuración Express ejecuta diagnósticos técnicos de manera local en tu teléfono.\n\n" +
                "• No recolecta ni almacena datos personales en servidores externos.\n" +
                "• No utiliza permisos de ubicación ni accede a llamadas o contactos.\n" +
                "• El reporte a SAC solo se envía si tú presionas voluntariamente la tarjeta 'Enviar'."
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
