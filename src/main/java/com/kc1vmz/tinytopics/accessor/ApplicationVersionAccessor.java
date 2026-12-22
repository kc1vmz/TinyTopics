package com.kc1vmz.tinytopics.accessor;

import com.kc1vmz.tinytopics.model.ApplicationVersion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ApplicationVersionAccessor {
    private final ApplicationVersion version;
    public ApplicationVersionAccessor(@Value("${tt.application-version.version}") String version,
            @Value("${tt.application-version.author}") String author,
            @Value("${tt.application-version.copyright-year}") String copyrightYear,
            @Value("${tt.application-version.website}") String website) {
        this.version=new ApplicationVersion(version,author,copyrightYear,website);
    }
    public ApplicationVersion get() { return version; }
}
