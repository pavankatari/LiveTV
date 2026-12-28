package com.livetv.app.movies;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.R;
import com.livetv.app.data.Prefs;

/**
 * Movies activity - Future enhancement for parents/grandparents
 * Currently a stub. Add movie listing, posters, playback later.
 */
public class MoviesActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_movies);

        TextView header = findViewById(R.id.moviesHeader);
        if (header != null) header.setText("Movies");

        TextView subtitle = findViewById(R.id.moviesSubtitle);
        if (subtitle != null) {
            subtitle.setText("Coming soon - Movies & Series section\n"
                    + "Add your movie playlists here for family viewing");
        }

        Toast.makeText(this, "Movies section coming in next update",
                Toast.LENGTH_SHORT).show();
    }
}
