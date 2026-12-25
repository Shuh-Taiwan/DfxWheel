import com.js.dfxplay.LocaleMapper;

import java.util.Locale;

/**
 * Host-side checks for the Auto language mapping. Run via
 * host_test/run_locale_test.sh. Exits non-zero on any mismatch.
 */
public class LocaleMapperTest {
    private static int failures = 0;

    private static void check(String label, Locale locale, String expected) {
        String actual = LocaleMapper.map(locale);
        boolean ok = expected.equals(actual);
        System.out.printf("%-28s -> %-6s (expected %-6s) %s%n",
                label, actual, expected, ok ? "OK" : "FAIL");
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) {
        check("zh-CN", Locale.forLanguageTag("zh-CN"), "en");
        check("zh-SG", Locale.forLanguageTag("zh-SG"), "en");
        check("zh-Hans", Locale.forLanguageTag("zh-Hans"), "en");
        check("zh-Hans-CN", Locale.forLanguageTag("zh-Hans-CN"), "en");
        check("zh (undetermined)", Locale.forLanguageTag("zh"), "en");
        check("zh-TW", Locale.forLanguageTag("zh-TW"), "zh-TW");
        check("zh-HK", Locale.forLanguageTag("zh-HK"), "zh-TW");
        check("zh-MO", Locale.forLanguageTag("zh-MO"), "zh-TW");
        check("zh-Hant", Locale.forLanguageTag("zh-Hant"), "zh-TW");
        check("zh-Hant-HK", Locale.forLanguageTag("zh-Hant-HK"), "zh-TW");
        check("en-US", Locale.forLanguageTag("en-US"), "en");
        check("ja-JP", Locale.forLanguageTag("ja-JP"), "ja");
        check("pt-BR", Locale.forLanguageTag("pt-BR"), "pt-BR");
        check("pt-PT", Locale.forLanguageTag("pt-PT"), "pt-BR");
        check("ko-KR", Locale.forLanguageTag("ko-KR"), "ko");
        check("es-ES", Locale.forLanguageTag("es-ES"), "es");
        check("fr-FR", Locale.forLanguageTag("fr-FR"), "fr");
        check("de-DE", Locale.forLanguageTag("de-DE"), "de");
        check("it-IT (unknown)", Locale.forLanguageTag("it-IT"), "en");
        check("ru-RU (unknown)", Locale.forLanguageTag("ru-RU"), "en");
        check("null", null, "en");
        if (failures > 0) {
            System.out.println(failures + " FAILURES");
            System.exit(1);
        }
        System.out.println("all locale mapping cases passed");
    }
}
