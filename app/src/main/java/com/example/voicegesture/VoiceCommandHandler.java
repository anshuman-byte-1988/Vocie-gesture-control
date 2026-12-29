package com.example.voicegesture;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VoiceCommandHandler {

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final String[] openWords = {"open ", "launch "};
    private final String[] openSuffixes = {" kholo", " खोलो", " खोल दो", " खोलें", " चालू करो"};
    private final Map<String, String> hindiAppNames = new HashMap<>();

    private static final Pattern YT_SEARCH_EN = Pattern.compile(
            "^(?:search|play|find)\s+(.+?)\s+(?:on|in)\s+youtube$", Pattern.CASE_INSENSITIVE);
    private static final Pattern YT_PREFIX_EN = Pattern.compile(
            "^youtube\s+(?:search|play)\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern YT_SEARCH_HI = Pattern.compile(
            "^(?:youtube|यूट्यूब)\s+(?:par|पर|mein|में)\s+(.+?)\s+(?:search|खोजो|सर्च|चलाओ).*$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CHROME_SEARCH_EN = Pattern.compile(
            "^(?:search|find|google)\s+(.+?)\s+(?:on|in)\s+(?:chrome|google|browser)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GOOGLE_PREFIX = Pattern.compile(
            "^(?:google|chrome)\s+search\s+(.+)$", Pattern.CASE_INSENSITIVE);

    public VoiceCommandHandler(Context context) {
        this.context = context;
        hindiAppNames.put("व्हाट्सऐप", "whatsapp");
        hindiAppNames.put("व्हाट्सएप", "whatsapp");
        hindiAppNames.put("वॉट्सऐप", "whatsapp");
        hindiAppNames.put("यूट्यूब", "youtube");
        hindiAppNames.put("कैमरा", "camera");
        hindiAppNames.put("गैलरी", "gallery");
        hindiAppNames.put("सेटिंग्स", "settings");
        hindiAppNames.put("सेटिंग", "settings");
        hindiAppNames.put("क्रोम", "chrome");
        hindiAppNames.put("इंस्टाग्राम", "instagram");
        hindiAppNames.put("फेसबुक", "facebook");
        hindiAppNames.put("जीमेल", "gmail");
        hindiAppNames.put("मैप्स", "maps");
        hindiAppNames.put("फोन", "phone");
        hindiAppNames.put("फ़ोन", "phone");
        hindiAppNames.put("मैसेज", "messages");
        hindiAppNames.put("कैलकुलेटर", "calculator");
        hindiAppNames.put("घड़ी", "clock");
        hindiAppNames.put("प्ले स्टोर", "play store");
    }

    public String handle(String raw, float cursorX, float cursorY) {
        String original = raw.trim();
        String text = original.toLowerCase(Locale.ROOT);
        ControlAccessibilityService svc = ControlAccessibilityService.instance;
        if (svc == null) return "Turn on accessibility control first";

        String ytQuery = matchGroup(YT_SEARCH_EN, original);
        if (ytQuery == null) ytQuery = matchGroup(YT_PREFIX_EN, original);
        if (ytQuery == null) ytQuery = matchGroup(YT_SEARCH_HI, original);
        if (ytQuery != null && !ytQuery.isEmpty()) {
            return searchOnYouTube(svc, ytQuery.trim());
        }

        String webQuery = matchGroup(CHROME_SEARCH_EN, original);
        if (webQuery == null) webQuery = matchGroup(GOOGLE_PREFIX, original);
        if (webQuery != null && !webQuery.isEmpty()) {
            boolean preferChrome = text.contains("chrome");
            return searchOnWeb(webQuery.trim(), preferChrome);
        }

        if (text.startsWith("type ")) {
            return typeText(svc, original.substring(5).trim(), true);
        } else if (text.startsWith("write ")) {
            return typeText(svc, original.substring(6).trim(), true);
        } else if (text.startsWith("लिखो ")) {
            return typeText(svc, original.substring(5).trim(), true);
        } else if (text.endsWith(" लिखो")) {
            return typeText(svc, original.substring(0, original.length() - 5).trim(), true);
        } else if (has(text, "clear text", "delete text", "टेक्स्ट साफ करो")) {
            return svc.clearFocusedField() ? "Cleared text" : "No text field focused";
        } else if (text.equals("send") || text.equals("press enter") || text.equals("submit")
                || text.equals("send message") || text.equals("भेजो") || text.equals("भेजें")) {
            return svc.submitFocusedInput() ? "Submitted" : "Could not find Send/Enter";
        } else if (text.startsWith("send ")) {
            String msg = original.substring(5).trim();
            if (svc.typeIntoFocusedField(msg, false)) {
                mainHandler.postDelayed(svc::submitFocusedInput, 250);
                return "Sending: " + msg;
            }
            return "Focus a message box first";
        }

        if (text.startsWith("search ")) {
            String query = original.substring(7).trim();
            if (!query.isEmpty()) {
                if (svc.typeIntoFocusedField(query, false)) {
                    mainHandler.postDelayed(svc::submitFocusedInput, 250);
                    return "Searching: " + query;
                }
                return searchOnWeb(query, false);
            }
        }

        if (text.equals("left click") || text.equals("click here")) {
            svc.tapAt(cursorX, cursorY);
            return "Left click";
        } else if (text.equals("right click") || text.equals("long press")) {
            svc.longPressAt(cursorX, cursorY);
            return "Right click";
        }

        for (String w : openWords) {
            if (text.startsWith(w)) {
                return openByName(svc, text.substring(w.length()).trim());
            }
        }
        for (String s : openSuffixes) {
            if (text.endsWith(s)) {
                return openByName(svc, text.substring(0, text.length() - s.length()).trim());
            }
        }

        if (has(text, "go back", "पीछे जाओ", "पीछे", "wapas", "वापस", "back")) {
            svc.goBack();
            return "Back";
        } else if (has(text, "go home", "होम जाओ", "होम", "home", "घर")) {
            svc.goHome();
            return "Home";
        } else if (has(text, "recent", "रीसेंट", "हाल के ऐप")) {
            svc.openRecents();
            return "Recent apps";
        } else if (has(text, "scroll down", "नीचे स्क्रॉल", "नीचे जाओ", "neeche", "नीचे")) {
            svc.scrollDown();
            return "Scroll down";
        } else if (has(text, "scroll up", "ऊपर स्क्रॉल", "ऊपर जाओ", "upar", "ऊपर")) {
            svc.scrollUp();
            return "Scroll up";
        } else if (has(text, "swipe left", "बाएं स्वाइप", "बाएँ स्वाइप", "बाएं", "बाएँ")) {
            svc.swipeLeft();
            return "Swipe left";
        } else if (has(text, "swipe right", "दाएं स्वाइप", "दाएँ स्वाइप", "दाएं", "दाएँ")) {
            svc.swipeRight();
            return "Swipe right";
        } else if (has(text, "notifications", "नोटिफिकेशन", "नोटिफ़िकेशन")) {
            svc.openNotifications();
            return "Notifications";
        } else if (text.equals("tap") || text.equals("click") || text.equals("टैप")
                || text.equals("क्लिक") || text.equals("दबाओ")) {
            svc.tapCenter();
            return "Tap";
        } else if (text.startsWith("click on ") || text.startsWith("tap on ")) {
            return clickTarget(svc, original.substring(text.indexOf(" on ") + 4).trim());
        } else if (text.endsWith(" पर क्लिक करो")) {
            return clickTarget(svc, original.substring(0, original.length() - " पर क्लिक करो".length()).trim());
        } else if (text.endsWith(" दबाओ")) {
            return clickTarget(svc, original.substring(0, original.length() - " दबाओ".length()).trim());
        }

        return "Heard: " + original;
    }

    private String typeText(ControlAccessibilityService svc, String content, boolean append) {
        if (content.isEmpty()) return "Nothing to type";
        return svc.typeIntoFocusedField(content, append)
                ? "Typed: " + content
                : "No focused text box found";
    }

    private String searchOnYouTube(ControlAccessibilityService svc, String query) {
        if ("com.google.android.youtube".equals(svc.getForegroundPackageName())) {
            if (svc.typeIntoFocusedField(query, false)) {
                mainHandler.postDelayed(svc::submitFocusedInput, 250);
                return "YouTube search: " + query;
            }
        }

        try {
            Intent ytSearch = new Intent(Intent.ACTION_SEARCH);
            ytSearch.setPackage("com.google.android.youtube");
            ytSearch.putExtra(SearchManager.QUERY, query);
            ytSearch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(ytSearch);
            return "YouTube: " + query;
        } catch (Exception ignored) {
            try {
                Uri uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query));
                Intent fallback = new Intent(Intent.ACTION_VIEW, uri);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return "YouTube: " + query;
            } catch (Exception e) {
                return "Could not open YouTube";
            }
        }
    }

    private String searchOnWeb(String query, boolean preferChrome) {
        Uri uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query));
        if (preferChrome) {
            try {
                Intent chrome = new Intent(Intent.ACTION_VIEW, uri);
                chrome.setPackage("com.android.chrome");
                chrome.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(chrome);
                return "Chrome: " + query;
            } catch (Exception ignored) {
            }
        }
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, uri);
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(web);
            return "Search: " + query;
        } catch (Exception e) {
            return "Could not open browser";
        }
    }

    private String matchGroup(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.matches() ? m.group(1) : null;
    }

    private boolean has(String text, String... phrases) {
        for (String p : phrases) {
            if (text.contains(p)) return true;
        }
        return false;
    }

    private String clickTarget(ControlAccessibilityService svc, String target) {
        return svc.clickByText(target) ? "Clicked " + target : "Could not find " + target;
    }

    private String openByName(ControlAccessibilityService svc, String name) {
        if (name.equals("notifications") || name.equals("नोटिफिकेशन") || name.equals("नोटिफ़िकेशन")) {
            svc.openNotifications();
            return "Notifications";
        }
        return openApp(name) ? "Opening " + name : "No app named " + name;
    }

    private boolean openApp(String spokenName) {
        String wanted = hindiAppNames.containsKey(spokenName)
                ? hindiAppNames.get(spokenName)
                : spokenName;
        PackageManager pm = context.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        for (ApplicationInfo app : apps) {
            Intent intent = pm.getLaunchIntentForPackage(app.packageName);
            if (intent == null) continue;
            String label = pm.getApplicationLabel(app).toString().toLowerCase(Locale.ROOT);
            if (label.contains(wanted)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return true;
            }
        }
        return false;
    }
}
