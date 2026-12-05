package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

@Entity
@Table(name = "media_assets")
public class MediaAsset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 40)
    private String contentType;
    @Lob @Column(nullable = false)
    private byte[] content;

    protected MediaAsset() {}
    public MediaAsset(String contentType, byte[] content) { this.contentType = contentType; this.content = content.clone(); }
    public Long getId() { return id; }
    public String getContentType() { return contentType; }
    public byte[] getContent() { return content.clone(); }
}
