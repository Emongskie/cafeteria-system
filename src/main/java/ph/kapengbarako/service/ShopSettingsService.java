package ph.kapengbarako.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.dto.ApiDtos.SettingsDto;
import ph.kapengbarako.dto.ApiDtos.SettingsInput;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.ShopSettings;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.ShopSettingsRepository;

@Service
public class ShopSettingsService {
    private static final long SETTINGS_ID = 1L;
    private final ShopSettingsRepository settings;
    private final ActivityLogRepository activities;
    private final Clock clock;

    public ShopSettingsService(ShopSettingsRepository settings, ActivityLogRepository activities, Clock clock) {
        this.settings=settings; this.activities=activities; this.clock=clock;
    }

    @Transactional
    public SettingsDto get() { return dto(settings.findById(SETTINGS_ID).orElseGet(this::createDefault)); }

    @Transactional
    public SettingsDto update(SettingsInput input) {
        ShopSettings saved=settings.findById(SETTINGS_ID).orElseGet(this::createDefault);
        saved.update(input.shopName().trim(), input.location().trim(), input.telephone().trim(), input.mobile().trim(),
            input.businessDays().trim(), input.businessHours().trim(), input.lowStockNotifications(),
            input.outOfStockNotifications(), input.newOrderNotifications(), input.paymentNotifications());
        activities.save(new ActivityLog("Updated shop and notification settings", Instant.now(clock)));
        return dto(saved);
    }

    @Transactional
    public void updateOwnerName(String name) {
        ShopSettings saved=settings.findById(SETTINGS_ID).orElseGet(this::createDefault);
        saved.updateOwnerName(name);
    }

    private ShopSettings createDefault() {
        return settings.save(new ShopSettings("Kapeng Barako", "Antipolo City, Rizal, Philippines",
            "(02) 8123 4567", "09459608326", "Monday – Saturday", "8:00 AM – 8:00 PM"));
    }

    private static SettingsDto dto(ShopSettings s) {
        return new SettingsDto(s.getShopName(),s.getOwnerName(),s.getLocation(),s.getTelephone(),s.getMobile(),s.getBusinessDays(),s.getBusinessHours(),
            s.isLowStockNotifications(),s.isOutOfStockNotifications(),s.isNewOrderNotifications(),s.isPaymentNotifications());
    }
}
