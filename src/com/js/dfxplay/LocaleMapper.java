package com.js.dfxplay;

import java.util.Locale;

/**
 * Pure function mapping a device locale to one of the eight supported
 * UI languages, for the "Auto (follow device)" language option.
 *
 * Simplified Chinese is intentionally not supported: a Simplified
 * Chinese device (zh-CN / zh-SG / script Hans, or zh where the script
 * cannot be determined) is treated as an English device. Only
 * Traditional Chinese regions (zh-TW / zh-HK / zh-MO / script Hant)
 * get Traditional Chinese. This is explicit because Android resource
 * fallback alone might match values-zh-rTW for a zh-CN device merely
 * because both are "zh".
 */
public final class LocaleMapper {
    public static final String TAG_TRADITIONAL_CHINESE = "zh-TW";
    public static final String TAG_ENGLISH = "en";
    public static final String TAG_JAPANESE = "ja";
    public static final String TAG_PORTUGUESE_BR = "pt-BR";
    public static final String TAG_KOREAN = "ko";
    public static final String TAG_SPANISH = "es";
    public static final String TAG_FRENCH = "fr";
    public static final String TAG_GERMAN = "de";

    private LocaleMapper() {
    }

    /** Returns a supported language tag for the given device locale. */
    public static String map(Locale locale) {
        if (locale == null) {
            return TAG_ENGLISH;
        }
        String language = locale.getLanguage();
        if (language == null) {
            return TAG_ENGLISH;
        }
        language = language.toLowerCase(Locale.ROOT);
        switch (language) {
            case "zh": {
                String script = locale.getScript();
                if (script != null && script.equalsIgnoreCase("Hant")) {
                    return TAG_TRADITIONAL_CHINESE;
                }
                if (script != null && script.equalsIgnoreCase("Hans")) {
                    return TAG_ENGLISH;
                }
                String country = locale.getCountry();
                if (country != null) {
                    country = country.toUpperCase(Locale.ROOT);
                    if (country.equals("TW") || country.equals("HK") || country.equals("MO")) {
                        return TAG_TRADITIONAL_CHINESE;
                    }
                }
                // zh-CN, zh-SG, or undetermined: treat as English device.
                return TAG_ENGLISH;
            }
            case "en":
                return TAG_ENGLISH;
            case "ja":
                return TAG_JAPANESE;
            case "pt":
                return TAG_PORTUGUESE_BR;
            case "ko":
                return TAG_KOREAN;
            case "es":
                return TAG_SPANISH;
            case "fr":
                return TAG_FRENCH;
            case "de":
                return TAG_GERMAN;
            default:
                return TAG_ENGLISH;
        }
    }

    public static Locale localeForTag(String tag) {
        switch (tag) {
            case TAG_TRADITIONAL_CHINESE:
                return new Locale.Builder().setLanguage("zh").setRegion("TW").build();
            case TAG_PORTUGUESE_BR:
                return new Locale.Builder().setLanguage("pt").setRegion("BR").build();
            default:
                return new Locale.Builder().setLanguage(tag).build();
        }
    }
}
