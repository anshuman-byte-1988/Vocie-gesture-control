package com.example.voicegesture;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class VoiceCommandHandler {

    private final Context context;

    // Words that mean "open", in English and Hindi
    private final String[] openWords = {"open ", "launch "};
    private final String[] openSuffixes = {" kholo", " खोलो", " खोल दो", " खोलें", " चालू करो"};

    // Hindi spellings of common apps, so "व्हाट्सऐप खोलो" finds WhatsApp
    private final Map<String, String> hindiAppNames = new HashMap<>();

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

    // Returns a short message describing what was done
    public String handle(String raw) {
        String text = raw.toLowerCase(Locale.ROOT).trim();
        ControlAccessibilityService svc = ControlAccessibilityService.instance;
        if (svc == null) return "Turn on accessibility control first";

        // Open an app: "open whatsapp", "whatsapp kholo", "व्हाट्सऐप खोलो"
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
            return clickTarget(svc, text.substring(text.indexOf(" on ") + 4).trim());
        } else if (text.endsWith(" पर क्लिक करो")) {
            return clickTarget(svc, text.substring(0, text.length() - " पर क्लिक करो".length()).trim());
        } else if (text.endsWith(" दबाओ")) {
            return clickTarget(svc, text.substring(0, text.length() - " दबाओ".length()).trim());
        }

        return "Did not understand: " + text;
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
