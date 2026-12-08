package ph.kapengbarako.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import ph.kapengbarako.entity.MediaAsset;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.ProductRepository;
import ph.kapengbarako.service.FileStorageService;

class MediaControllerTest {
    private final FileStorageService files = org.mockito.Mockito.mock(FileStorageService.class);
    private final ProductRepository products = org.mockito.Mockito.mock(ProductRepository.class);
    private final OwnerProfileRepository profiles = org.mockito.Mockito.mock(OwnerProfileRepository.class);
    private final MediaController controller = new MediaController(files, products, profiles);

    @Test void servesAnImageWhenItBelongsToAnAvailableProduct() {
        byte[] content = new byte[] {1, 2, 3};
        when(products.existsByImageUrlAndAvailableTrue("/api/media/12")).thenReturn(true);
        when(profiles.existsByPhotoUrl("/api/media/12")).thenReturn(false);
        when(files.get(12)).thenReturn(new MediaAsset("image/png", content));

        var response = controller.publicProductImage(12);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertArrayEquals(content, response.getBody());
        assertEquals("max-age=31536000, public, immutable", response.getHeaders().getCacheControl());
    }

    @Test void doesNotExposeAnOwnerPortraitThroughThePublicProductRoute() {
        when(products.existsByImageUrlAndAvailableTrue("/api/media/12")).thenReturn(true);
        when(profiles.existsByPhotoUrl("/api/media/12")).thenReturn(true);

        var response = controller.publicProductImage(12);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test void keepsTheKnownProductionOwnerPortraitPrivateEvenWhenLinkedAsAProductImage() {
        when(products.existsByImageUrlAndAvailableTrue("/api/media/4")).thenReturn(true);

        var response = controller.publicProductImage(4);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test void keepsPrivateOwnerMediaOutOfBrowserCaches() {
        when(files.get(12)).thenReturn(new MediaAsset("image/png", new byte[] {1, 2, 3}));

        var response = controller.image(12);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("no-store", response.getHeaders().getCacheControl());
    }

    @Test void doesNotServeMediaThatIsNotReferencedByAnAvailableProduct() {
        when(products.existsByImageUrlAndAvailableTrue("/api/media/12")).thenReturn(false);

        var response = controller.publicProductImage(12);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }
}
