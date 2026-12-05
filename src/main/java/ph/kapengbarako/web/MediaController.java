package ph.kapengbarako.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ph.kapengbarako.entity.MediaAsset;
import ph.kapengbarako.service.FileStorageService;

@RestController
@RequestMapping("/api/media")
public class MediaController {
    private final FileStorageService files;
    public MediaController(FileStorageService files) { this.files = files; }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> image(@PathVariable long id) {
        MediaAsset asset = files.get(id);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(asset.getContentType()))
            .cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .body(asset.getContent());
    }
}
