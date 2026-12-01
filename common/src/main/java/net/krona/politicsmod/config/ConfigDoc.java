package net.krona.politicsmod.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** What a config value means: written above it in the file and shown in the settings screen (English; the screen uses config.politicsmod.&lt;field&gt;.desc when translated). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ConfigDoc {
    String value();
}
