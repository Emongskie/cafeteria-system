package ph.kapengbarako.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.entity.MediaAsset;
import ph.kapengbarako.repository.MediaAssetRepository;

@Service
public class FileStorageService {
    private final MediaAssetRepository assets;

    public FileStorageService(MediaAssetRepository assets) { this.assets = assets; }

    @Transactional
    public String storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an image file");
        if (file.getSize() > 5_000_000) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be 5 MB or smaller");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!type.equals("image/jpeg") && !type.equals("image/png")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPEG or PNG image");
        try {
            byte[] bytes = file.getBytes();
            boolean jpegSignature = bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            boolean pngSignature = bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a;
            if ((type.equals("image/jpeg") && !jpegSignature) || (type.equals("image/png") && !pngSignature)
                || !isDecodableImage(bytes)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected file is not a valid JPEG or PNG image");
            }
            MediaAsset saved = assets.saveAndFlush(new MediaAsset(type, bytes));
            return "/api/media/" + saved.getId();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The image could not be read", e);
        }
    }

    private boolean isDecodableImage(byte[] bytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) return false;
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 6000 || height > 6000 || (long) width * height > 25_000_000L) {
                    throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Image dimensions are too large; choose a smaller photo");
                }
                var image = reader.read(0);
                if (image == null) return false;
                image.flush();
                return true;
            } finally {
                reader.dispose();
            }
        }
    }

    @Transactional(readOnly = true)
    public MediaAsset get(long id) {
        return assets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found"));
    }
}
