package com.kc1vmz.tinytopics.accessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class ApplicationLicenseAccessor {
    private final String text;
    public ApplicationLicenseAccessor(@Value("classpath:licenses/GPL-3.0.txt") Resource license) throws IOException {
        try (var input=license.getInputStream()) { text=new String(input.readAllBytes(),StandardCharsets.UTF_8); }
    }
    public String getText() { return text; }
}
