package com.mario.weatherglyph

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.concurrent.thread
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var txtStatus: TextView
    private lateinit var btnUpdateWeather: Button
    private lateinit var btnOpenGlyphManager: Button

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    // Empezamos con valores por defecto, pero los sobreescribiremos con la ubicación real
    private var latitude: Double = 41.3874
    private var longitude: Double = 2.1686

    private val LOCATION_PERMISSION_REQUEST = 1001


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        txtStatus = findViewById(R.id.txtStatus)
        btnUpdateWeather = findViewById(R.id.btnUpdateWeather)
        btnOpenGlyphManager = findViewById(R.id.btnOpenGlyphManager)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        btnUpdateWeather.setOnClickListener {
            // AHORA: primero pedimos ubicación, luego el clima
            requestLocationAndFetchWeather()
        }

        btnOpenGlyphManager.setOnClickListener {
            openGlyphToysManager()
        }
    }


    private fun requestLocationAndFetchWeather() {
        val fineLocationPerm = android.Manifest.permission.ACCESS_FINE_LOCATION

        // 1) ¿Tenemos permiso?
        if (ContextCompat.checkSelfPermission(this, fineLocationPerm)
            != PackageManager.PERMISSION_GRANTED
        ) {
            // 2) Si no, lo pedimos
            ActivityCompat.requestPermissions(
                this,
                arrayOf(fineLocationPerm),
                LOCATION_PERMISSION_REQUEST
            )
        } else {
            // 3) Si ya lo tenemos, obtenemos la ubicación
            getLastLocationAndFetchWeather()
        }
    }

    @Suppress("MissingPermission") // Ya habremos comprobado antes el permiso
    private fun getLastLocationAndFetchWeather() {
        txtStatus.text = "Obteniendo ubicación..."

        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    latitude = location.latitude
                    longitude = location.longitude
                    txtStatus.text = "Ubicación: %.4f, %.4f\nDescargando clima...".format(latitude, longitude)
                    // Ahora sí: usamos estas coords reales
                    fetchWeather()
                } else {
                    txtStatus.text = "No se ha podido obtener la ubicación. Usando coords por defecto."
                    fetchWeather()
                }
            }
            .addOnFailureListener { e ->
                txtStatus.text = "Error obteniendo ubicación: ${e.message}. Usando coords por defecto."
                fetchWeather()
            }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permiso concedido → volvemos a intentar con ubicación
                getLastLocationAndFetchWeather()
            } else {
                // Permiso denegado → seguimos usando coords por defecto
                txtStatus.text = "Permiso de ubicación denegado. Usando coords por defecto."
                fetchWeather()
            }
        }
    }


    private fun openGlyphToysManager() {
        // Intent oficial de Nothing para abrir el gestor de Glyph Toys
        val intent = Intent().apply {
            component = ComponentName(
                "com.nothing.thirdparty",
                "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity"
            )
        }
        startActivity(intent)
    }

    private fun fetchWeather() {
        txtStatus.text = "Descargando clima..."

        thread {
            try {
                val urlStr =
                    "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code"
                val url = URL(urlStr)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 5000
                conn.readTimeout = 5000

                val responseCode = conn.responseCode
                if (responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val current = json.getJSONObject("current")
                    val temp = current.getDouble("temperature_2m")
                    val code = current.getInt("weather_code")

                    // Guardamos en el repositorio para que el Service lo use
                    WeatherRepository.lastTemperatureC = temp
                    WeatherRepository.lastWeatherCode = code

                    runOnUiThread {
                        txtStatus.text = "Temp: %.1f°C (code: %d)".format(temp, code)

                        // Avisamos al servicio del Glyph para que repinte con los nuevos datos
                        val serviceIntent = Intent(this@MainActivity, WeatherGlyphToyService::class.java)
                        startService(serviceIntent)
                    }
                } else {
                    runOnUiThread {
                        txtStatus.text = "Error HTTP: $responseCode"
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    txtStatus.text = "Error: ${e.message}"
                }
            }
        }
    }
}
