package ph.kapengbarako.web;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AndroidApkDownloadController {
    private static final String APK_MIME_TYPE = "application/vnd.android.package-archive";
    private final Resource apk = new ClassPathResource("static/downloads/kapeng-barako.apk");

    @GetMapping("/downloads/kapeng-barako.apk")
    public void downloadApk(HttpServletResponse response) throws IOException {
        if (!apk.exists()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(APK_MIME_TYPE);
        response.setCharacterEncoding(null);
        response.setHeader(HttpHeaders.CONTENT_TYPE, APK_MIME_TYPE);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"kapeng-barako.apk\"");
        response.setHeader(HttpHeaders.CONTENT_LENGTH, Long.toString(apk.contentLength()));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, must-revalidate");
        try (InputStream input = apk.getInputStream()) {
            input.transferTo(response.getOutputStream());
        }
        response.flushBuffer();
    }
}
