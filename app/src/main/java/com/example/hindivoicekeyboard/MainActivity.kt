package com.example.hindivoicekeyboard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Setup screen: enable the keyboard, pick it, and grant the microphone permission. */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "Hindi Voice to English\n\n" +
                "Hindi me boliye, English me type hoga.\n\n" +
                "Setup (3 steps):"
            textSize = 18f
        })

        root.addView(Button(this).apply {
            text = "1. Keyboard enable karein"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        })
        root.addView(Button(this).apply {
            text = "2. Microphone permission dein"
            setOnClickListener {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            }
        })
        root.addView(Button(this).apply {
            text = "3. Is keyboard ko chunein"
            setOnClickListener {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showInputMethodPicker()
            }
        })

        root.addView(TextView(this).apply {
            text = "\nPehli baar internet chahiye (translation model download hota hai)."
            textSize = 14f
        })

        setContentView(root)
    }
}
