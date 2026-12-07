package ph.kapengbarako.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AndroidApkDownloadController {
    private static final String APK_MIME_TYPE = "application/vnd.android.package-archive";
    private final Resource apk = new ClassPathResource("static/downloads/kapeng-barako.apk");

    @GetMapping(value = "/downloads/kapeng-barako.apk", produces = APK_MIME_TYPE)
    public ResponseEntity<Resource> downloadApk() throws IOException {
        if (!apk.exists()) return ResponseEntity.notFound().build();

        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(APK_MIME_TYPE))
            .contentLength(apk.contentLength())
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("kapeng-barako.apk", StandardCharsets.UTF_8).build().toString())
            .cacheControl(CacheControl.noCache().mustRevalidate())
            .body(apk);
    }
}
