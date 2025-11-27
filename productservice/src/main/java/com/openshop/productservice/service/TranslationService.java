package com.openshop.productservice.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import space.dynomake.libretranslate.Language;
import space.dynomake.libretranslate.Translator;


import java.util.*;

@Service
public class TranslationService {

    private static final Logger logger = LoggerFactory.getLogger(TranslationService.class);

    @Value("${libretranslate.api.url:http://localhost:5050/translate}")
    private String libretranslateUrl;

    @Value("${libretranslate.enabled:true}")
    private boolean translationEnabled;

    // Map of language codes to LibreTranslate Language enum
    private static final Map<String, Language> LANGUAGE_MAP = new HashMap<>();

    static {
        // Major languages supported by LibreTranslate
        LANGUAGE_MAP.put("en", Language.ENGLISH);
        LANGUAGE_MAP.put("es", Language.SPANISH);
        LANGUAGE_MAP.put("fr", Language.FRENCH);
        LANGUAGE_MAP.put("de", Language.GERMAN);
        LANGUAGE_MAP.put("it", Language.ITALIAN);
        LANGUAGE_MAP.put("pt", Language.PORTUGUESE);
        LANGUAGE_MAP.put("ru", Language.RUSSIAN);
        LANGUAGE_MAP.put("zh", Language.CHINESE);
        LANGUAGE_MAP.put("ja", Language.JAPANESE);
        LANGUAGE_MAP.put("ko", Language.KOREAN);
        LANGUAGE_MAP.put("ar", Language.ARABIC);
        LANGUAGE_MAP.put("hi", Language.HINDI);
//        LANGUAGE_MAP.put("th", Language.THAI);
//        LANGUAGE_MAP.put("vi", Language.VIETNAMESE);
        LANGUAGE_MAP.put("tr", Language.TURKISH);
        LANGUAGE_MAP.put("pl", Language.POLISH);
        LANGUAGE_MAP.put("nl", Language.DUTCH);
        LANGUAGE_MAP.put("sv", Language.SWEDISH);
        LANGUAGE_MAP.put("da", Language.DANISH);
//        LANGUAGE_MAP.put("no", Language.NORWEGIAN);
        LANGUAGE_MAP.put("fi", Language.FINNISH);
        LANGUAGE_MAP.put("cs", Language.CZECH);
        LANGUAGE_MAP.put("hu", Language.HUNGARIAN);
//        LANGUAGE_MAP.put("ro", Language.ROMANIAN);
//        LANGUAGE_MAP.put("bg", Language.BULGARIAN);
//        LANGUAGE_MAP.put("hr", Language.CROATIAN);
        LANGUAGE_MAP.put("sk", Language.SLOVAK);
//        LANGUAGE_MAP.put("sl", Language.SLOVENIAN);
//        LANGUAGE_MAP.put("et", Language.ESTONIAN);
//        LANGUAGE_MAP.put("lv", Language.LATVIAN);
//        LANGUAGE_MAP.put("lt", Language.LITHUANIAN);
        LANGUAGE_MAP.put("uk", Language.UKRAINIAN);
//        LANGUAGE_MAP.put("be", Language.BELARUSIAN);
//        LANGUAGE_MAP.put("sq", Language.ALBANIAN);
//        LANGUAGE_MAP.put("mk", Language.MACEDONIAN);
//        LANGUAGE_MAP.put("eu", Language.BASQUE);
        LANGUAGE_MAP.put("ca", Language.CATALAN);
//        LANGUAGE_MAP.put("gl", Language.GALICIAN);
        LANGUAGE_MAP.put("fa", Language.PERSIAN);
//        LANGUAGE_MAP.put("ur", Language.URDU);
//        LANGUAGE_MAP.put("bn", Language.BENGALI);
        LANGUAGE_MAP.put("id", Language.INDONESIAN);
//        LANGUAGE_MAP.put("ms", Language.MALAY);
//        LANGUAGE_MAP.put("tl", Language.TAGALOG);
        LANGUAGE_MAP.put("he", Language.HEBREW);
        LANGUAGE_MAP.put("ga", Language.IRISH);
//        LANGUAGE_MAP.put("ky", Language.KYRGYZ);
        LANGUAGE_MAP.put("az", Language.AZERBAIJANI);
        LANGUAGE_MAP.put("eo", Language.ESPERANTO);
        LANGUAGE_MAP.put("el", Language.GREEK);
    }

    @PostConstruct
    public void initializeTranslator() {
        if (translationEnabled) {
            try {
                // Configure LibreTranslate URL - use the URL directly since it already includes /translate
                Translator.setUrlApi(libretranslateUrl);
                logger.info("LibreTranslate configured with URL: {}", libretranslateUrl);
            } catch (Exception e) {
                logger.error("Failed to configure LibreTranslate: {}", e.getMessage());
            }
        }
    }

    /**
     * Translate text from English to target language
     */
    public String translateDescription(String description, String targetLanguage) {
        // Return original if translation is disabled or language is English
        if (!translationEnabled || "en".equals(targetLanguage) || targetLanguage == null) {
            return description;
        }

        // Return original if description is null or empty
        if (description == null || description.trim().isEmpty()) {
            return description;
        }

        try {
            Language targetLang = LANGUAGE_MAP.get(targetLanguage.toLowerCase());
            if (targetLang == null) {
                logger.warn("Unsupported language: {}. Returning original description.", targetLanguage);
                return description;
            }

            // Translate from English to target language
            String translatedText = Translator.translate(Language.ENGLISH, targetLang, description);
            logger.debug("Translated description from en to {}: {} -> {}",
                    targetLanguage, description.substring(0, Math.min(50, description.length())),
                    translatedText.substring(0, Math.min(50, translatedText.length())));

            return translatedText;

        } catch (Exception e) {
            logger.error("Translation failed for language {}: {}", targetLanguage, e.getMessage());
            // Return original description if translation fails
            return description;
        }
    }

    /**
     * Check if a language is supported
     */
    public boolean isLanguageSupported(String languageCode) {
        return LANGUAGE_MAP.containsKey(languageCode.toLowerCase());
    }

    /**
     * Get list of supported language codes
     */
    public Set<String> getSupportedLanguages() {
        return LANGUAGE_MAP.keySet();
    }

    /**
     * Get translation status
     */
    public boolean isTranslationEnabled() {
        return translationEnabled;
    }
}
