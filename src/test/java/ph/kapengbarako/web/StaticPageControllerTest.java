package ph.kapengbarako.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.springframework.core.io.ClassPathResource;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class StaticPageControllerTest {
    private final StaticPageController pages = new StaticPageController();

    @Test void htmlPagesRevalidateAndReferenceContentVersionedAssets() throws Exception {
        var shop = pages.shop(null);
        var owner = pages.owner(null);
        var staff = pages.staffLogin(null);
        String shopHtml = new String(shop.getBody(), StandardCharsets.UTF_8);
        String ownerHtml = new String(owner.getBody(), StandardCharsets.UTF_8);
        String staffHtml = new String(staff.getBody(), StandardCharsets.UTF_8);

        assertTrue(shop.getHeaders().getCacheControl().contains("no-cache"));
        assertTrue(owner.getHeaders().getCacheControl().contains("must-revalidate"));
        assertTrue(shopHtml.matches("(?s).*?/shop\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/splash\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(ownerHtml.matches("(?s).*?/splash\\.css\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/pwa\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/manifest\\.webmanifest\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/kapeng-barako-logo\\.png\\?v=[a-f0-9]{20}.*"));
        assertTrue(ownerHtml.matches("(?s).*?/app\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(staffHtml.contains("Staff Workspace"));
        assertTrue(staffHtml.contains("Create Account"));
        assertTrue(staffHtml.matches("(?s).*?/staff-login\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(staffHtml.matches("(?s).*?/staff-login\\.css\\?v=[a-f0-9]{20}.*"));
        assertNotNull(shop.getHeaders().getETag());
        assertEquals(304, pages.shop(shop.getHeaders().getETag()).getStatusCode().value());

        String manifest = new String(new ClassPathResource("static/manifest.webmanifest").getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(manifest.contains("\"name\": \"KAPENG BARAKO\""));
        assertTrue(manifest.contains("\"display\": \"standalone\""));
        assertTrue(manifest.contains("\"sizes\":\"192x192\""));
        assertTrue(manifest.contains("\"sizes\":\"512x512\""));
        assertTrue(manifest.contains("\"purpose\":\"maskable\""));
        assertTrue(manifest.contains("/pwa-icon-192.png"));
        assertTrue(manifest.contains("/pwa-icon-512.png"));
        assertEquals(192, ImageIO.read(new ClassPathResource("static/pwa-icon-192.png").getInputStream()).getWidth());
        assertEquals(512, ImageIO.read(new ClassPathResource("static/pwa-icon-512.png").getInputStream()).getWidth());
        assertEquals(192, ImageIO.read(new ClassPathResource("static/pwa-icon-maskable-192.png").getInputStream()).getHeight());
        assertEquals(512, ImageIO.read(new ClassPathResource("static/pwa-icon-maskable-512.png").getInputStream()).getHeight());
    }

    @Test void serviceWorkerAlwaysRevalidatesWhileFingerprintedAssetsCanBeImmutable() throws Exception {
        CacheHeadersFilter filter = new CacheHeadersFilter();
        MockHttpServletRequest html = new MockHttpServletRequest("GET", "/owner.html");
        MockHttpServletResponse htmlResponse = new MockHttpServletResponse();
        filter.doFilter(html, htmlResponse, (request, response) -> {});
        assertEquals("no-cache, max-age=0, must-revalidate", htmlResponse.getHeader("Cache-Control"));

        MockHttpServletRequest worker = new MockHttpServletRequest("GET", "/sw.js");
        MockHttpServletResponse workerResponse = new MockHttpServletResponse();
        filter.doFilter(worker, workerResponse, (request, response) -> {});
        assertEquals("no-cache, max-age=0, must-revalidate", workerResponse.getHeader("Cache-Control"));

        MockHttpServletRequest api = new MockHttpServletRequest("GET", "/api/public/orders/track/private-token");
        MockHttpServletResponse apiResponse = new MockHttpServletResponse();
        filter.doFilter(api, apiResponse, (request, response) -> {});
        assertEquals("no-store, private", apiResponse.getHeader("Cache-Control"));

        MockHttpServletRequest trackingPage = new MockHttpServletRequest("GET", "/track.html");
        MockHttpServletResponse trackingResponse = new MockHttpServletResponse();
        filter.doFilter(trackingPage, trackingResponse, (request, response) -> {});
        assertEquals("no-store, private", trackingResponse.getHeader("Cache-Control"));

        MockHttpServletRequest asset = new MockHttpServletRequest("GET", "/shop.js");
        asset.setParameter("v", "fingerprint");
        MockHttpServletResponse assetResponse = new MockHttpServletResponse();
        filter.doFilter(asset, assetResponse, (request, response) -> {});
        assertEquals("public, max-age=31536000, immutable", assetResponse.getHeader("Cache-Control"));
    }
}
