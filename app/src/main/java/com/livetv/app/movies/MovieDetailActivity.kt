package com.livetv.app.movies

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.TextView
import com.livetv.app.R
import com.livetv.app.data.Prefs

/**
 * Movie detail - Future enhancement
 */
class MovieDetailActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_movie_detail)

        val header: TextView? = findViewById(R.id.movieDetailHeader)
        header?.text = "Movie Details"
    }
}
