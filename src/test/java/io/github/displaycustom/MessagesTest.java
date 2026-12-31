package io.github.displaycustom;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessagesTest {
    @TempDir Path directory;

    @Test void selectsPlayerLanguageAndPreservesPlaceholderValues() throws Exception {
        var messages = new Messages(directory, "zh_cn", true);
        assertEquals("自定义展示实体", messages.text(Locale.SIMPLIFIED_CHINESE, "plugin.name"));
        assertEquals("Display Custom", messages.text(Locale.UK, "plugin.name"));
        var error = Messages.failure("error.model.named", "$1\\{2}");
        assertEquals("Model not found: $1\\{2}.", messages.error(Locale.US, error));
        assertEquals("模型不存在: $1\\{2}", messages.error(Locale.CHINA, error));
    }

    @Test void loadsOverridesAndFallsBackToTheServerAndBuiltInLanguages() throws Exception {
        Files.writeString(directory.resolve("fr_fr.properties"), "plugin.name=Présentation\n");
        Files.writeString(directory.resolve("en_us.properties"), "command.list.empty=No displays.\n");

        var french = new Messages(directory, "en_us", true);
        assertEquals("Présentation", french.text(Locale.FRANCE, "plugin.name"));
        assertEquals("No displays.", french.text(Locale.FRANCE, "command.list.empty"));
        assertEquals("Display Custom", french.text(Locale.GERMANY, "plugin.name"));

        var fixed = new Messages(directory, "zh_cn", false);
        assertEquals("自定义展示实体", fixed.text(Locale.US, "plugin.name"));
    }

    @Test void selectsTraditionalChineseAndAllowsServerOverrides() throws Exception {
        Files.writeString(directory.resolve("zh_tw.properties"), "help.category.info=自訂分類\n");
        var messages = new Messages(directory, "en_us", true);
        assertEquals("zh_tw", messages.language(Locale.TAIWAN));
        assertEquals("zh_tw", messages.language(Locale.forLanguageTag("zh-Hant-HK")));
        assertEquals("zh_tw", messages.language(Locale.forLanguageTag("zh-MO")));
        assertEquals("zh_cn", messages.language(Locale.forLanguageTag("zh-Hans-SG")));
        assertEquals("自訂分類", messages.text(Locale.TAIWAN, "help.category.info"));
        assertEquals("指令說明", messages.text(Locale.TAIWAN, "help.title", "測試").split(" · ")[1]);
        assertEquals("zh_tw", new Messages(directory, "zh_tw", false).language(Locale.US));
    }

    @Test void bundledLanguagesCoverTheSameHelpAndPluginMessages() throws Exception {
        var english = catalog("en_us");
        for (String language : Messages.builtinLanguages()) {
            assertEquals(english.stringPropertyNames(), catalog(language).stringPropertyNames(), language);
        }
    }

    private static Properties catalog(String language) throws Exception {
        var properties = new Properties();
        try (var reader = new java.io.InputStreamReader(Messages.class.getResourceAsStream("/lang/" + language + ".properties"),
            java.nio.charset.StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
