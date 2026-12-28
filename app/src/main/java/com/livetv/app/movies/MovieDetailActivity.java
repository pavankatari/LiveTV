package com.livetv.app.movies;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.widget.TextView;

import com.livetv.app.R;
import com.livetv.app.data.Prefs;

/**
 * Movie detail - Future enhancement
 */
public class MovieDetailActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_movie_detail);

        TextView header = findViewById(R.id.movieDetailHeader);
        if (header != null) header.setText("Movie Details");
    }
}
