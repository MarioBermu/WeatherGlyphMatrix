package com.mario.weatherglyph

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.os.IBinder
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixFrame
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import java.util.Locale


import com.nothing.ketchum.GlyphMatrixManager
import com.nothing.ketchum.GlyphMatrixObject

class WeatherGlyphToyService : Service() {

    private var glyphManager: GlyphMatrixManager? = null
    private var callback: GlyphMatrixManager.Callback? = null

    private var isInitialized: Boolean = false

    // Bucle de alternancia temp/icono
    private val handler = Handler(Looper.getMainLooper())
    private var showTempFrame = true

    // Tamaño lógico de cada carácter de la fuente pixel
    private val CHAR_W = 5
    private val CHAR_H = 7

    // Fuentes 5x7: cada string es una fila, '1' = pixel encendido, '0' = apagado
    private val FONT_5x7: Map<Char, Array<String>> = mapOf(
        '0' to arrayOf(
            "01110",
            "10001",
            "10011",
            "10101",
            "11001",
            "10001",
            "01110"
        ),
        '1' to arrayOf(
            "00100",
            "01100",
            "00100",
            "00100",
            "00100",
            "00100",
            "01110"
        ),
        '2' to arrayOf(
            "01110",
            "10001",
            "00001",
            "00010",
            "00100",
            "01000",
            "11111"
        ),
        '3' to arrayOf(
            "01110",
            "10001",
            "00001",
            "00110",
            "00001",
            "10001",
            "01110"
        ),
        '4' to arrayOf(
            "00010",
            "00110",
            "01010",
            "10010",
            "11111",
            "00010",
            "00010"
        ),
        '5' to arrayOf(
            "11111",
            "10000",
            "11110",
            "00001",
            "00001",
            "10001",
            "01110"
        ),
        '6' to arrayOf(
            "00110",
            "01000",
            "10000",
            "11110",
            "10001",
            "10001",
            "01110"
        ),
        '7' to arrayOf(
            "11111",
            "00001",
            "00010",
            "00100",
            "01000",
            "01000",
            "01000"
        ),
        '8' to arrayOf(
            "01110",
            "10001",
            "10001",
            "01110",
            "10001",
            "10001",
            "01110"
        ),
        '9' to arrayOf(
            "01110",
            "10001",
            "10001",
            "01111",
            "00001",
            "00010",
            "01100"
        ),
        '.' to arrayOf(
            "00000",
            "00000",
            "00000",
            "00000",
            "00000",
            "00110",
            "00110"
        ),
        'º' to arrayOf(   // pequeño circulito arriba
            "01100",
            "10010",
            "10010",
            "01100",
            "00000",
            "00000",
            "00000"
        )
    )

    // Dibuja un carácter de la fuente en el canvas a partir de la matriz 5x7
    private fun drawPixelChar(
        canvas: Canvas,
        ch: Char,
        originX: Int,
        originY: Int,
        cellSize: Int,
        paint: Paint
    ) {
        val pattern = FONT_5x7[ch] ?: return
        for (row in 0 until CHAR_H) {
            val line = pattern[row]
            for (col in 0 until CHAR_W) {
                if (line[col] == '1') {
                    val x = originX + col * cellSize
                    val y = originY + row * cellSize
                    canvas.drawRect(
                        x.toFloat(),
                        y.toFloat(),
                        (x + cellSize).toFloat(),
                        (y + cellSize).toFloat(),
                        paint
                    )
                }
            }
        }
    }


    override fun onBind(intent: Intent?): IBinder? {
        initGlyph()
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Cada vez que MainActivity actualiza el clima y llama a startService,
        // nos aseguramos de que el Glyph está inicializado y el loop activo.
        if (isInitialized && glyphManager != null) {
            // Re-render con los nuevos datos de WeatherRepository
            renderWeatherFrame()
        } else {
            initGlyph()
        }
        return START_NOT_STICKY
    }


    override fun onUnbind(intent: Intent?): Boolean {
        glyphManager?.unInit()
        glyphManager = null
        callback = null
        isInitialized = false
        return super.onUnbind(intent)
    }


    /**
     * Inicializa el GlyphMatrixManager y registra el dispositivo (Nothing Phone 3).
     */
    private fun initGlyph() {
        if (isInitialized && glyphManager != null) {
            // Ya está listo → solo nos aseguramos de que el loop corre
            startWeatherAnimationLoop()
            return
        }

        glyphManager = GlyphMatrixManager.getInstance(applicationContext)

        callback = object : GlyphMatrixManager.Callback {
            override fun onServiceConnected(name: ComponentName?) {
                glyphManager?.register(Glyph.DEVICE_23112)
                isInitialized = true
                startWeatherAnimationLoop()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                isInitialized = false
                handler.removeCallbacksAndMessages(null)
            }
        }

        glyphManager?.init(callback)
    }



    /**
     * Lee los datos de WeatherRepository y los muestra como texto en la matriz.
     */
    private fun showWeatherOnMatrix() {
        val temp = WeatherRepository.lastTemperatureC
        val code = WeatherRepository.lastWeatherCode

        // Si aún no tenemos datos, mostramos "--°C"
        val baseText = if (temp != null) {
            "%.1f°".format(temp)
        } else {
            "--°C"
        }
        val icon = weatherIconForCode(code)

        val fullText = if (temp != null) {
            "$baseText $icon"
        } else {
            "--°C"
        }





        // 1) Creamos un objeto de texto para el Matrix
        val textBuilder = GlyphMatrixObject.Builder()
        val textObject = textBuilder
            .setText(fullText)
            // Posición dentro de la matriz 25x25 (ajustaremos si se ve raro)
            .setPosition(2, 10)
            // Escala (100 = tamaño normal, puedes probar 80, 120, etc.)
            .setScale(100)
            .build()

        // 2) Creamos un frame con ese objeto
        val frameBuilder = GlyphMatrixFrame.Builder()
        val frame = frameBuilder
            .addTop(textObject)
            .build(applicationContext)

        // 3) Enviamos el frame al Glyph Matrix
        // Según la versión del SDK puede ser setMatrixFrame(frame.render()) o setAppMatrixFrame(frame)
        glyphManager?.setMatrixFrame(frame.render())
    }

    private fun weatherIconForCode(code: Int?): String {
        return when (code) {
            in 0..1 -> "☀"    // despejado
            in 2..3 -> "⛅"    // algo nublado
            in 45..48 -> "🌫" // niebla
            in 51..57 -> "🌦" // llovizna
            in 61..67 -> "🌧" // lluvia
            in 71..77 -> "❄" // nieve
            in 80..82 -> "🌧" // chubascos
            in 95..99 -> "⛈" // tormenta
            else -> "·"      // desconocido
        }
    }

    private fun buildTemperatureBitmap(temp: Double): Bitmap {
        val size = 25
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Fondo apagado
        canvas.drawColor(Color.BLACK)

        val paint = Paint().apply {
            color = Color.WHITE
            isAntiAlias = false   // importante para que parezcan píxeles, no borrones
            style = Paint.Style.FILL
        }

        // Texto EXACTO que quieres: 13.4º
        val tempText = String.format(Locale.US, "%.1fº", temp)  // ej: "13.4º"

        // Parámetros de escala de la fuente dentro de los 25x25
        val cellSize = 2   // cada "pixel lógico" será un cuadrado de 2x2
        val chars = tempText.length

        // Ancho lógico = (caracteres * (CHAR_W + 1)) - 1 columnas
        val logicalWidth = chars * (CHAR_W + 1) - 1
        val totalWidthPx = logicalWidth * cellSize
        val totalHeightPx = CHAR_H * cellSize

        // Centramos el bloque de texto dentro de 25x25
        val offsetX = (size - totalWidthPx) / 2
        val offsetY = (size - totalHeightPx) / 2

        var x = offsetX
        for (ch in tempText) {
            drawPixelChar(canvas, ch, x, offsetY, cellSize, paint)
            // Dejamos 1 columna de espacio entre caracteres
            x += (CHAR_W + 1) * cellSize
        }

        return bitmap
    }


    private fun buildIconBitmap(code: Int?): Bitmap {
        val size = 25
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.BLACK)

        val paint = Paint().apply {
            color = Color.WHITE
            isAntiAlias = false
            style = Paint.Style.FILL
        }

        // Vamos a usar una cuadrícula 9x9 escalada con cellSize=2 → 18x18 px centrado
        val cellSize = 2
        val gridSize = 9
        val totalPx = gridSize * cellSize
        val offsetX = (size - totalPx) / 2
        val offsetY = (size - totalPx) / 2

        // Definimos patrones simples 9x9
        val pattern: Array<String> = when (code) {
            in 0..1 -> arrayOf( // Sol
                "000111000",
                "001111100",
                "011111110",
                "011111110",
                "111111111",
                "011111110",
                "011111110",
                "001111100",
                "000111000"
            )
            in 2..3 -> arrayOf( // Nube
                "000000000",
                "000111100",
                "001111110",
                "011111111",
                "111111111",
                "111111111",
                "011111110",
                "001111100",
                "000000000"
            )
            in 51..67, in 80..82 -> arrayOf( // Lluvia (nube + gotas)
                "000111000",
                "001111100",
                "011111110",
                "111111111",
                "111111111",
                "000000000",
                "001001000",
                "000010000",
                "001001000"
            )
            in 71..77 -> arrayOf( // Nieve
                "000000000",
                "000111000",
                "000111000",
                "111111111",
                "000111000",
                "000111000",
                "000000000",
                "000111000",
                "000111000"
            )
            in 95..99 -> arrayOf( // Tormenta (nube + rayo)
                "000111000",
                "001111100",
                "011111110",
                "111111111",
                "111111111",
                "000011000",
                "000111000",
                "001110000",
                "000100000"
            )
            else -> arrayOf( // Desconocido: puntito en medio
                "000000000",
                "000000000",
                "000000000",
                "000010000",
                "000111000",
                "000010000",
                "000000000",
                "000000000",
                "000000000"
            )
        }

        for (row in 0 until gridSize) {
            val line = pattern[row]
            for (col in 0 until gridSize) {
                if (line[col] == '1') {
                    val x = offsetX + col * cellSize
                    val y = offsetY + row * cellSize
                    canvas.drawRect(
                        x.toFloat(),
                        y.toFloat(),
                        (x + cellSize).toFloat(),
                        (y + cellSize).toFloat(),
                        paint
                    )
                }
            }
        }

        return bitmap
    }


    private fun renderWeatherFrame() {
        val gm = glyphManager ?: return
        val temp = WeatherRepository.lastTemperatureC ?: return
        val code = WeatherRepository.lastWeatherCode

        val bitmap = if (showTempFrame) {
            buildTemperatureBitmap(temp)
        } else {
            buildIconBitmap(code)
        }

        val objBuilder = GlyphMatrixObject.Builder()
        val imageObject = objBuilder
            .setImageSource(bitmap)   // o el método equivalente en tu SDK
            .setPosition(0, 0)
            .setScale(100)
            .build()

        val frameBuilder = GlyphMatrixFrame.Builder()
        val frame = frameBuilder
            .addTop(imageObject)
            .build(applicationContext)

        gm.setMatrixFrame(frame.render())
    }


    private fun startWeatherAnimationLoop() {
        // Cancelamos cualquier loop anterior por si acaso
        handler.removeCallbacksAndMessages(null)

        // Runnable que alterna cada 1.5 segundos
        val runnable = object : Runnable {
            override fun run() {
                renderWeatherFrame()
                showTempFrame = !showTempFrame
                handler.postDelayed(this, 1500L)  // 1500 ms = 1.5 s
            }
        }

        // Empezamos
        handler.post(runnable)
    }


}
