package ph.kapengbarako.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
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
        assertTrue(shopHtml.matches("(?s).*?/unregister-sw\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/kapeng-barako-logo\\.png\\?v=[a-f0-9]{20}.*"));
        assertTrue(ownerHtml.matches("(?s).*?/app\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(staffHtml.contains("Staff Workspace"));
        assertTrue(staffHtml.contains("Create Account"));
        assertTrue(staffHtml.matches("(?s).*?/staff-login\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(staffHtml.matches("(?s).*?/staff-login\\.css\\?v=[a-f0-9]{20}.*"));
        assertNotNull(shop.getHeaders().getETag());
        assertEquals(304, pages.shop(shop.getHeaders().getETag()).getStatusCode().value());

        String loginHtml = new String(new ClassPathResource("static/login.html").getContentAsByteArray(), StandardCharsets.UTF_8);
        String trackHtml = new String(new ClassPathResource("static/track.html").getContentAsByteArray(), StandardCharsets.UTF_8);
        for (String html : List.of(shopHtml, ownerHtml, staffHtml, loginHtml, trackHtml)) {
            assertFalse(html.contains("Install App"));
            assertFalse(html.toLowerCase().contains(".apk"));
            assertFalse(html.contains("manifest.webmanifest"));
        }
        String shopScript = new String(new ClassPathResource("static/shop.js").getContentAsByteArray(), StandardCharsets.UTF_8);
        String ownerScript = new String(new ClassPathResource("static/app.js").getContentAsByteArray(), StandardCharsets.UTF_8);
        assertFalse(shopScript.contains("beforeinstallprompt"));
        assertFalse(shopScript.contains("appinstalled"));
        assertFalse(ownerScript.contains("serviceWorker.register"));
        assertFalse(shopScript.contains("serviceWorker.register"));
        String cleanup = new String(new ClassPathResource("static/unregister-sw.js").getContentAsByteArray(), StandardCharsets.UTF_8);
        String retirementWorker = new String(new ClassPathResource("static/sw.js").getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(cleanup.contains("getRegistrations"));
        assertTrue(cleanup.contains("registration.unregister()"));
        assertTrue(retirementWorker.contains("self.registration.unregister()"));
        assertFalse(retirementWorker.contains("addEventListener(\"fetch\""));
    }

    @Test void retirementWorkerAndSensitiveRoutesRevalidateOrAvoidCachingWhileHashedAssetsAndMediaAreCached() throws Exception {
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

        MockHttpServletRequest video = new MockHttpServletRequest("GET", "/coffee-commercial.mp4");
        video.setParameter("v", "content-hash");
        MockHttpServletResponse videoResponse = new MockHttpServletResponse();
        filter.doFilter(video, videoResponse, (request, response) -> {});
        assertEquals("public, max-age=31536000, immutable", videoResponse.getHeader("Cache-Control"));
    }
}
