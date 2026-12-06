package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "owner_profile")
public class OwnerProfile {
    @Id private Long id = 1L;
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 180) private String tagline;
    @Column(name = "photo_url", nullable = false, length = 500) private String photoUrl;
    @Column(nullable = false, length = 220, columnDefinition = "varchar(220) default 'Antipolo City, Rizal, Philippines'") private String location = "Antipolo City, Rizal, Philippines";
    protected OwnerProfile() {}
    public OwnerProfile(String name, String tagline, String photoUrl) { this.name = name; this.tagline = tagline; this.photoUrl = photoUrl; }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getTagline() { return tagline; }
    public String getPhotoUrl() { return photoUrl; }
    public String getLocation() { return location == null || location.isBlank() ? "Antipolo City, Rizal, Philippines" : location; }
    public void update(String name, String tagline) { this.name = name; this.tagline = tagline; }
    public void updateLocation(String location) { this.location = location == null || location.isBlank() ? "Antipolo City, Rizal, Philippines" : location.trim(); }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
}
