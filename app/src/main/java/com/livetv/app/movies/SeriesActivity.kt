package com.livetv.app.movies

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.R
import com.livetv.app.data.Prefs

/** Series section - future enhancement (stub for now). */
class SeriesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_movies)
        findViewById<TextView>(R.id.moviesHeader)?.text = "Series"
        findViewById<TextView>(R.id.moviesSubtitle)?.text =
            "Coming soon - Series section\nAdd your series playlists here for family viewing"
        Toast.makeText(this, "Series section coming in a future update", Toast.LENGTH_SHORT).show()
    }
}
