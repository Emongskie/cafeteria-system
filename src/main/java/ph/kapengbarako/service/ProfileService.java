package ph.kapengbarako.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.dto.ApiDtos.OwnerDto;
import ph.kapengbarako.dto.ApiDtos.BusinessDto;
import ph.kapengbarako.dto.ApiDtos.ProfileInput;
import ph.kapengbarako.dto.ApiDtos.SettingsDto;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.OwnerProfile;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.OwnerProfileRepository;

@Service
public class ProfileService {
    private final OwnerProfileRepository profiles;
    private final ActivityLogRepository activities;
    private final Clock clock;
    private final ShopSettingsService shopSettings;
    public ProfileService(OwnerProfileRepository profiles, ActivityLogRepository activities, Clock clock, ShopSettingsService shopSettings) {
        this.profiles = profiles; this.activities = activities; this.clock = clock; this.shopSettings=shopSettings;
    }
    @Transactional(readOnly = true)
    public OwnerDto get() { return dto(profiles.findById(1L).orElse(new OwnerProfile("Owner", "Para sa puso mong ginago.", "/icon.svg"))); }
    public BusinessDto business() {
        var owner = get(); SettingsDto settings = shopSettings.get();
        String ownerName = owner.name() == null || owner.name().isBlank() || "Owner".equalsIgnoreCase(owner.name())
            ? "Mark Justine C. Heguellina" : owner.name();
        return new BusinessDto(settings.shopName(), owner.tagline(), ownerName, settings.location(), settings.telephone(),
            settings.mobile(), settings.businessDays(), settings.businessHours());
    }
    @Transactional
    public OwnerDto update(ProfileInput input) {
        OwnerProfile profile = profiles.findById(1L).orElseGet(() -> profiles.save(new OwnerProfile(input.name(), input.tagline(), "/icon.svg")));
        profile.update(input.name().trim(), input.tagline().trim());
        profile.updateLocation(input.location());
        activities.save(new ActivityLog("Updated owner profile", Instant.now(clock)));
        return dto(profile);
    }
    @Transactional
    public OwnerDto updatePhoto(String url) {
        OwnerProfile profile = profiles.findById(1L).orElseGet(() -> profiles.save(new OwnerProfile("Owner", "Para sa puso mong ginago.", url)));
        profile.setPhotoUrl(url);
        activities.save(new ActivityLog("Updated owner profile photo", Instant.now(clock)));
        return dto(profile);
    }
    private static OwnerDto dto(OwnerProfile profile) { return new OwnerDto(profile.getName(), profile.getTagline(), profile.getPhotoUrl(), profile.getLocation()); }
}
