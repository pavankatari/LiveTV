package com.livetv.app.movies

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.R
import com.livetv.app.data.Prefs

/**
 * Movies activity - Future enhancement for parents/grandparents
 * Currently a stub. Add movie listing, posters, playback later.
 */
class MoviesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_movies)

        val header: TextView? = findViewById(R.id.moviesHeader)
        header?.text = "Movies"

        val subtitle: TextView? = findViewById(R.id.moviesSubtitle)
        subtitle?.text = "Coming soon - Movies & Series section\n" +
            "Add your movie playlists here for family viewing"

        Toast.makeText(this, "Movies section coming in next update",
            Toast.LENGTH_SHORT).show()
    }
}
