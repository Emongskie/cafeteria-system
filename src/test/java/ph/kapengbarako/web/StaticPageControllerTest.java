package ph.kapengbarako.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class StaticPageControllerTest {
    private final StaticPageController pages = new StaticPageController();

    @Test void htmlPagesRevalidateAndReferenceContentVersionedAssets() throws Exception {
        var shop = pages.shop(null);
        var owner = pages.owner(null);
        String shopHtml = new String(shop.getBody(), StandardCharsets.UTF_8);
        String ownerHtml = new String(owner.getBody(), StandardCharsets.UTF_8);

        assertTrue(shop.getHeaders().getCacheControl().contains("no-cache"));
        assertTrue(owner.getHeaders().getCacheControl().contains("must-revalidate"));
        assertTrue(shopHtml.matches("(?s).*?/shop\\.js\\?v=[a-f0-9]{20}.*"));
        assertTrue(shopHtml.matches("(?s).*?/kapeng-barako-logo\\.png\\?v=[a-f0-9]{20}.*"));
        assertTrue(ownerHtml.matches("(?s).*?/app\\.js\\?v=[a-f0-9]{20}.*"));
        assertNotNull(shop.getHeaders().getETag());
        assertEquals(304, pages.shop(shop.getHeaders().getETag()).getStatusCode().value());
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

        MockHttpServletRequest asset = new MockHttpServletRequest("GET", "/shop.js");
        asset.setParameter("v", "fingerprint");
        MockHttpServletResponse assetResponse = new MockHttpServletResponse();
        filter.doFilter(asset, assetResponse, (request, response) -> {});
        assertEquals("public, max-age=31536000, immutable", assetResponse.getHeader("Cache-Control"));
    }
}
