package ph.kapengbarako.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.Duration;
import ph.kapengbarako.entity.MediaAsset;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.ProductRepository;
import ph.kapengbarako.service.FileStorageService;

@RestController
@RequestMapping("/api")
public class MediaController {
    // Existing production asset 4 is an owner's portrait and must never be served publicly.
    private static final long PRIVATE_OWNER_PORTRAIT_MEDIA_ID = 4L;
    private final FileStorageService files;
    private final ProductRepository products;
    private final OwnerProfileRepository profiles;
    public MediaController(FileStorageService files, ProductRepository products, OwnerProfileRepository profiles) {
        this.files = files; this.products = products; this.profiles = profiles;
    }

    @GetMapping("/media/{id}")
    public ResponseEntity<byte[]> image(@PathVariable long id) {
        return response(files.get(id), false);
    }

    @GetMapping("/public/media/{id}")
    public ResponseEntity<byte[]> publicProductImage(@PathVariable long id) {
        String privateUrl = "/api/media/" + id;
        if (id == PRIVATE_OWNER_PORTRAIT_MEDIA_ID
                || !products.existsByImageUrlAndAvailableTrue(privateUrl)
                || profiles.existsByPhotoUrl(privateUrl)) {
            return ResponseEntity.notFound().build();
        }
        return response(files.get(id), true);
    }

    private ResponseEntity<byte[]> response(MediaAsset asset, boolean publicImmutable) {
        CacheControl cache = publicImmutable
            ? CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable()
            : CacheControl.noStore();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(asset.getContentType()))
            .cacheControl(cache)
            .header("X-Content-Type-Options", "nosniff")
            .body(asset.getContent());
    }
}
