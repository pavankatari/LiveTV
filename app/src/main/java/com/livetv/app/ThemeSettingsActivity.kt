package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Prefs

class ThemeSettingsActivity : Activity() {
    private lateinit var largeTextSwitch: Switch
    private lateinit var highContrastSwitch: Switch
    private lateinit var familyModeSwitch: Switch
    private lateinit var familyAutoPlaySwitch: Switch
    private lateinit var familyFavShelfSwitch: Switch
    private lateinit var pinEnabledSwitch: Switch
    private lateinit var pinSettingsSwitch: Switch
    private lateinit var pinPlaylistsSwitch: Switch
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_theme)
        largeTextSwitch = findViewById(R.id.largeTextSwitch)
        highContrastSwitch = findViewById(R.id.highContrastSwitch)
        familyModeSwitch = findViewById(R.id.familyModeSwitch)
        familyAutoPlaySwitch = findViewById(R.id.familyAutoPlaySwitch)
        familyFavShelfSwitch = findViewById(R.id.familyFavShelfSwitch)
        pinEnabledSwitch = findViewById(R.id.pinEnabledSwitch)
        pinSettingsSwitch = findViewById(R.id.pinSettingsSwitch)
        pinPlaylistsSwitch = findViewById(R.id.pinPlaylistsSwitch)
        status = findViewById(R.id.settingsStatusText)

        largeTextSwitch.isChecked = Prefs.getLargeText(this)
        highContrastSwitch.isChecked = Prefs.getHighContrast(this)
        familyModeSwitch.isChecked = Prefs.getFamilyMode(this)
        familyAutoPlaySwitch.isChecked = Prefs.getFamilyAutoplay(this)
        familyFavShelfSwitch.isChecked = Prefs.getFamilyFavShelf(this)
        pinEnabledSwitch.isChecked = Prefs.getPinEnabled(this)
        pinSettingsSwitch.isChecked = Prefs.getPinLockSettings(this)
        pinPlaylistsSwitch.isChecked = Prefs.getPinLockPlaylists(this)
        updateStatus()

        largeTextSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setLargeText(this, checked)
            updateStatus()
        }
        highContrastSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setHighContrast(this, checked)
            updateStatus()
        }
        familyModeSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setFamilyMode(this, checked)
            familyAutoPlaySwitch.isEnabled = checked
            familyFavShelfSwitch.isEnabled = checked
            updateStatus()
        }
        familyAutoPlaySwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setFamilyAutoplay(this, checked)
        }
        familyFavShelfSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setFamilyFavShelf(this, checked)
        }

        pinEnabledSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setPinEnabled(this, checked)
            if (checked && Prefs.getPinCode(this).isEmpty()) {
                setPinDialog()
            }
            pinSettingsSwitch.isEnabled = checked
            pinPlaylistsSwitch.isEnabled = checked
            updateStatus()
        }
        pinSettingsSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setPinLockSettings(this, checked)
        }
        pinPlaylistsSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setPinLockPlaylists(this, checked)
        }

        pinSettingsSwitch.isEnabled = Prefs.getPinEnabled(this)
        pinPlaylistsSwitch.isEnabled = Prefs.getPinEnabled(this)

        findViewById<Button>(R.id.btnSetPin).setOnClickListener { setPinDialog() }

        findViewById<Button>(R.id.btnTheme).setOnClickListener { showThemePicker() }
        findViewById<Button>(R.id.btnAccentColor).setOnClickListener { showAccentPicker() }
    }

    private fun updateStatus() {
        val s = StringBuilder()
        s.append("Theme: ").append(Prefs.getTheme(this)).append("  •  ")
        s.append("Accent: ").append(Prefs.getAccentColor(this)).append("  •  ")
        s.append("Family Mode: ").append(if (Prefs.getFamilyMode(this)) "On" else "Off").append("  •  ")
        s.append("PIN Lock: ").append(if (Prefs.getPinEnabled(this)) "On" else "Off")
        status.text = s.toString()
    }

    private fun setPinDialog() {
        val input = EditText(this)
        input.hint = "4-digit PIN"
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.setFilters(arrayOf(android.text.InputFilter.LengthFilter(4)))
        AlertDialog.Builder(this)
            .setTitle("Set PIN Lock")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val code = input.text.toString().trim()
                if (code.length != 4) {
                    Toast.makeText(this, "Enter exactly 4 digits", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                Prefs.setPinCode(this, code)
                if (!Prefs.getPinEnabled(this)) Prefs.setPinEnabled(this, true)
                pinEnabledSwitch.isChecked = true
                pinSettingsSwitch.isEnabled = true
                pinPlaylistsSwitch.isEnabled = true
                updateStatus()
            }
            .show()
    }

    private fun showThemePicker() {
        val themes = arrayOf("Dark", "Light", "Black")
        val sel = when {
            Prefs.getTheme(this) == "dark" -> 0
            Prefs.getTheme(this) == "light" -> 1
            else -> 2
        }
        AlertDialog.Builder(this).setTitle("Theme")
            .setSingleChoiceItems(themes, sel) { dialog, w ->
                val themeVal = when (w) {
                    0 -> "dark"
                    1 -> "light"
                    else -> "black"
                }
                Prefs.setTheme(this, themeVal)
                updateStatus()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAccentPicker() {
        val colors = arrayOf("Cyan (#22D3EE)", "Violet (#8B7CFF)", "Gold (#F5C518)", "Green (#4ADE80)", "Rose (#FB7185)")
        val vals = arrayOf("#22D3EE", "#8B7CFF", "#F5C518", "#4ADE80", "#FB7185")
        var sel = 0
        val cur = Prefs.getAccentColor(this)
        for (i in vals.indices) if (vals[i] == cur) sel = i
        AlertDialog.Builder(this).setTitle("Accent Color")
            .setSingleChoiceItems(colors, sel) { dialog, w ->
                Prefs.setAccentColor(this, vals[w])
                updateStatus()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
