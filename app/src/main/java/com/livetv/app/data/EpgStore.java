package com.livetv.app.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.livetv.app.model.Channel;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class EpgStore {
    private static final EpgStore INSTANCE = new EpgStore();

    public static class Programme {
        public String title;
        public long start;
        public long stop;
    }

    public static class NowNext {
        public String nowText;
        public String nextText;
        public String programmeTitle;
        public int progressPercent;
        public int minutesLeft;
    }

    private final Map<String, List<Programme>> byChannelId = new HashMap<>();
    private final Map<String, String> nameToId = new HashMap<>();
    private boolean loaded;
    private boolean loading;
    private final List<Runnable> pending = new ArrayList<>();

    private EpgStore() {}

    public static EpgStore getInstance() {
        return INSTANCE;
    }

    public synchronized boolean isLoaded() {
        return loaded;
    }

    public synchronized int channelCount() {
        return byChannelId.size();
    }

    public synchronized void reset() {
        byChannelId.clear();
        nameToId.clear();
        loaded = false;
        loading = false;
        pending.clear();
    }

    public void ensureLoaded(final Context context, final Runnable onDone) {
        final Handler main = new Handler(Looper.getMainLooper());
        synchronized (this) {
            if (loaded) {
                if (onDone != null) main.post(onDone);
                return;
            }
            if (onDone != null) pending.add(onDone);
            if (loading) {
                return;
            }
            String url = Prefs.getEpgUrl(context);
            if (url == null || url.isEmpty()) {
                List<Runnable> callbacks = new ArrayList<>(pending);
                pending.clear();
                for (Runnable r : callbacks) main.post(r);
                return;
            }
            loading = true;
            final String epgUrl = url;
            new Thread(() -> {
                boolean ok = false;
                HttpURLConnection connection = null;
                try {
                    URL target = new URL(epgUrl);
                    connection = (HttpURLConnection) target.openConnection();
                    connection.setInstanceFollowRedirects(true);
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(60000);
                    connection.setRequestProperty("User-Agent", "LiveTV/1.0 Android");
                    if (connection.getResponseCode() == 200) {
                        try (InputStream in = connection.getInputStream()) {
                            ok = parse(in);
                        }
                    }
                } catch (Exception ignored) {
                    ok = false;
                } finally {
                    if (connection != null) connection.disconnect();
                }
                final List<Runnable> callbacks;
                synchronized (EpgStore.this) {
                    loading = false;
                    loaded = ok;
                    callbacks = new ArrayList<>(pending);
                    pending.clear();
                }
                for (Runnable r : callbacks) main.post(r);
            }).start();
        }
    }

    private synchronized boolean parse(InputStream in) throws Exception {
        byChannelId.clear();
        nameToId.clear();
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(false);
        XmlPullParser parser = factory.newPullParser();
        parser.setInput(in, null);
        long now = System.currentTimeMillis();
        long from = now - 6L * 60 * 60 * 1000;
        long to = now + 48L * 60 * 60 * 1000;
        int count = 0;
        String currentChannelId = null;
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                String tag = parser.getName();
                if ("channel".equals(tag)) {
                    currentChannelId = parser.getAttributeValue(null, "id");
                } else if ("display-name".equals(tag) && currentChannelId != null) {
                    String text = parser.nextText();
                    if (text != null && !text.trim().isEmpty()) {
                        nameToId.put(normalize(text), currentChannelId);
                    }
                } else if ("programme".equals(tag)) {
                    String channelId = parser.getAttributeValue(null, "channel");
                    long start = parseXmlTvDate(parser.getAttributeValue(null, "start"));
                    long stop = parseXmlTvDate(parser.getAttributeValue(null, "stop"));
                    String title = null;
                    int inner = parser.next();
                    while (inner != XmlPullParser.END_DOCUMENT
                            && !(inner == XmlPullParser.END_TAG && "programme".equals(parser.getName()))) {
                        if (inner == XmlPullParser.START_TAG && "title".equals(parser.getName())) {
                            if (title == null) {
                                title = parser.nextText();
                            }
                        }
                        inner = parser.next();
                    }
                    if (title != null && channelId != null && stop > start
                            && stop > from && start < to) {
                        Programme p = new Programme();
                        p.title = title.trim();
                        p.start = start;
                        p.stop = stop;
                        List<Programme> list = byChannelId.get(channelId);
                        if (list == null) {
                            list = new ArrayList<>();
                            byChannelId.put(channelId, list);
                        }
                        list.add(p);
                        count++;
                    }
                }
            } else if (event == XmlPullParser.END_TAG && "channel".equals(parser.getName())) {
                currentChannelId = null;
            }
            event = parser.next();
        }
        for (List<Programme> list : byChannelId.values()) {
            Collections.sort(list, new Comparator<Programme>() {
                @Override
                public int compare(Programme a, Programme b) {
                    return Long.compare(a.start, b.start);
                }
            });
        }
        return count > 0;
    }

    public synchronized NowNext getNowNext(Channel channel) {
        if (!loaded || channel == null) {
            return null;
        }
        List<Programme> list = null;
        if (channel.tvgId != null && !channel.tvgId.isEmpty()) {
            list = byChannelId.get(channel.tvgId);
        }
        if (list == null) {
            String id = nameToId.get(normalize(channel.name));
            if (id != null) {
                list = byChannelId.get(id);
            }
        }
        if (list == null || list.isEmpty()) {
            return null;
        }
        long now = System.currentTimeMillis();
        Programme nowP = null;
        Programme nextP = null;
        for (Programme p : list) {
            if (p.start <= now && now < p.stop && nowP == null) {
                nowP = p;
            }
            if (p.start > now && nextP == null) {
                nextP = p;
            }
            if (nowP != null && nextP != null) {
                break;
            }
        }
        NowNext result = new NowNext();
        result.programmeTitle = nowP == null ? "" : nowP.title;
        if (nowP != null) {
            long duration = Math.max(1L, nowP.stop - nowP.start);
            result.progressPercent = (int) Math.max(0L, Math.min(100L,
                    (now - nowP.start) * 100L / duration));
            result.minutesLeft = (int) Math.max(0L,
                    (nowP.stop - now + 59999L) / 60000L);
        }
        result.nowText = nowP != null
                ? "Now: " + nowP.title + " (" + formatTime(nowP.start) + "-" + formatTime(nowP.stop) + ")"
                : "Now: --";
        result.nextText = nextP != null
                ? "Next: " + nextP.title + " (" + formatTime(nextP.start) + "-" + formatTime(nextP.stop) + ")"
                : "Next: --";
        return result;
    }

    private static String normalize(String text) {
        if (text == null) return "";
        String lower = text.toLowerCase(Locale.US);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static long parseXmlTvDate(String value) {
        if (value == null) return 0L;
        String v = value.trim().replace(" ", "");
        if (v.endsWith("Z")) {
            v = v.substring(0, v.length() - 1) + "+0000";
        }
        String[] patterns = {
                "yyyyMMddHHmmssZ",
                "yyyyMMddHHmmZ",
                "yyyyMMddHHmmss",
                "yyyyMMddHHmm"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat df = new SimpleDateFormat(pattern, Locale.US);
                df.setLenient(false);
                Date parsed = df.parse(v);
                if (parsed != null) {
                    return parsed.getTime();
                }
            } catch (ParseException ignored) {
            }
        }
        return 0L;
    }

    private static String formatTime(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(millis));
    }
}
