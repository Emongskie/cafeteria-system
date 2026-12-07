package ph.kapengbarako.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StaticPageController {
    private static final List<String> VERSIONED_ASSETS = List.of("app.css", "app.js", "shop.css", "shop.js", "splash.css", "splash.js",
        "login.css", "login.js", "staff-login.css", "staff-login.js", "track.css", "track.js", "kapeng-barako-logo.png", "feedback-qr.png",
        "icon.svg", "manifest.webmanifest", "pwa.js", "pwa-icon-192.png", "pwa-icon-512.png",
        "pwa-icon-maskable-192.png", "pwa-icon-maskable-512.png");

    @GetMapping(value = {"/", "/index.html"}, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> shop(@RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String etag) throws IOException {
        return page("index.html", etag);
    }

    @GetMapping(value = "/owner.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> owner(@RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String etag) throws IOException {
        return page("owner.html", etag);
    }

    @GetMapping(value = "/login.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> login(@RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String etag) throws IOException {
        return page("login.html", etag);
    }

    @GetMapping(value = "/staff-login.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> staffLogin(@RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String etag) throws IOException {
        return page("staff-login.html", etag);
    }

    @GetMapping(value = "/track.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> tracking(@RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String etag) throws IOException {
        return page("track.html", etag);
    }

    private ResponseEntity<byte[]> page(String fileName, String requestEtag) throws IOException {
        byte[] source = new ClassPathResource("static/" + fileName).getContentAsByteArray();
        String html = new String(source, StandardCharsets.UTF_8);
        for (String asset : VERSIONED_ASSETS) {
            String hash = assetHash(asset);
            Pattern reference = Pattern.compile("([\\\"'])/?" + Pattern.quote(asset) + "(?:\\?[^\\\"']*)?([\\\"'])");
            Matcher matcher = reference.matcher(html);
            StringBuffer versioned = new StringBuffer();
            while (matcher.find()) matcher.appendReplacement(versioned, Matcher.quoteReplacement(matcher.group(1) + "/" + asset + "?v=" + hash + matcher.group(2)));
            matcher.appendTail(versioned);
            html = versioned.toString();
        }
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        String responseEtag = "\"" + sha256(body) + "\"";
        if (responseEtag.equals(requestEtag)) return ResponseEntity.status(304).eTag(responseEtag).cacheControl(CacheControl.noCache().mustRevalidate()).build();
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).eTag(responseEtag)
            .cacheControl(CacheControl.noCache().mustRevalidate()).header(HttpHeaders.VARY, "Accept-Encoding").body(body);
    }

    private static String assetHash(String asset) throws IOException {
        return sha256(new ClassPathResource("static/" + asset).getContentAsByteArray()).substring(0, 20);
    }

    private static String sha256(byte[] content) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
