package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "shop_settings")
public class ShopSettings {
    @Id private Long id = 1L;
    @Column(name="shop_name", nullable=false, length=120) private String shopName;
    @Column(name="public_owner_name", nullable=false, length=120, columnDefinition="varchar(120) default 'Mark Justine C. Heguellina'")
    private String ownerName = "Mark Justine C. Heguellina";
    @Column(nullable=false, length=220) private String location;
    @Column(nullable=false, length=40) private String telephone;
    @Column(nullable=false, length=40) private String mobile;
    @Column(name="business_days", nullable=false, length=80) private String businessDays;
    @Column(name="business_hours", nullable=false, length=80) private String businessHours;
    @Column(name="low_stock_notifications", nullable=false) private boolean lowStockNotifications = true;
    @Column(name="out_of_stock_notifications", nullable=false) private boolean outOfStockNotifications = true;
    @Column(name="new_order_notifications", nullable=false) private boolean newOrderNotifications = true;
    @Column(name="payment_notifications", nullable=false) private boolean paymentNotifications = true;

    protected ShopSettings() {}
    public ShopSettings(String shopName, String location, String telephone, String mobile, String businessDays, String businessHours) {
        this.shopName=shopName; this.location=location; this.telephone=telephone; this.mobile=mobile;
        this.businessDays=businessDays; this.businessHours=businessHours;
    }
    public void update(String shopName, String location, String telephone, String mobile, String businessDays, String businessHours,
                       boolean lowStockNotifications, boolean outOfStockNotifications,
                       boolean newOrderNotifications, boolean paymentNotifications) {
        this.shopName=shopName; this.location=location; this.telephone=telephone; this.mobile=mobile;
        this.businessDays=businessDays; this.businessHours=businessHours;
        this.lowStockNotifications=lowStockNotifications; this.outOfStockNotifications=outOfStockNotifications;
        this.newOrderNotifications=newOrderNotifications; this.paymentNotifications=paymentNotifications;
    }
    public void updateOwnerName(String ownerName){if(ownerName!=null&&!ownerName.isBlank())this.ownerName=ownerName.trim();}
    public String getShopName(){return shopName;} public String getLocation(){return location;}
    public String getOwnerName(){return ownerName;}
    public String getTelephone(){return telephone;} public String getMobile(){return mobile;}
    public String getBusinessDays(){return businessDays;} public String getBusinessHours(){return businessHours;}
    public boolean isLowStockNotifications(){return lowStockNotifications;} public boolean isOutOfStockNotifications(){return outOfStockNotifications;}
    public boolean isNewOrderNotifications(){return newOrderNotifications;} public boolean isPaymentNotifications(){return paymentNotifications;}
}
