package ph.kapengbarako.web;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestPart;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.DashboardDto;
import ph.kapengbarako.dto.ApiDtos.OrderDto;
import ph.kapengbarako.dto.ApiDtos.OwnerDto;
import ph.kapengbarako.dto.ApiDtos.PaymentDto;
import ph.kapengbarako.dto.ApiDtos.ProductDto;
import ph.kapengbarako.dto.ApiDtos.ProductInput;
import ph.kapengbarako.dto.ApiDtos.ProfileInput;
import ph.kapengbarako.service.DashboardService;
import ph.kapengbarako.service.FileStorageService;
import ph.kapengbarako.service.OrderService;
import ph.kapengbarako.service.ProductService;
import ph.kapengbarako.service.ProfileService;
import ph.kapengbarako.service.ReceiptService;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final ProductService products;
    private final OrderService orders;
    private final ProfileService profiles;
    private final DashboardService dashboard;
    private final ReceiptService receipts;
    private final FileStorageService files;
    public ApiController(ProductService products, OrderService orders, ProfileService profiles,
                         DashboardService dashboard, ReceiptService receipts, FileStorageService files) {
        this.products = products; this.orders = orders; this.profiles = profiles; this.dashboard = dashboard;
        this.receipts = receipts; this.files = files;
    }

    @GetMapping("/products") public List<ProductDto> productList(@RequestParam(defaultValue="false") boolean includeUnavailable) { return products.list(includeUnavailable); }
    @GetMapping("/public/products") public List<ProductDto> publicProductList() { return products.list(false); }
    @PostMapping("/products") public ProductDto addProduct(@Valid @RequestBody ProductInput input) { return products.create(input); }
    @PutMapping("/products/{id}") public ProductDto editProduct(@PathVariable long id, @Valid @RequestBody ProductInput input) { return products.update(id, input); }
    @DeleteMapping("/products/{id}") public ResponseEntity<Void> deleteProduct(@PathVariable long id) { products.delete(id); return ResponseEntity.noContent().build(); }
    @PostMapping(value="/products/{id}/image", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductDto productImage(@PathVariable long id, @RequestPart("file") MultipartFile file) { return products.updateImage(id, files.storeImage(file)); }

    @GetMapping("/profile") public OwnerDto profile() { return profiles.get(); }
    @PutMapping("/profile") public OwnerDto editProfile(@Valid @RequestBody ProfileInput input) { return profiles.update(input); }
    @PostMapping(value="/profile/photo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public OwnerDto profilePhoto(@RequestPart("file") MultipartFile file) { return profiles.updatePhoto(files.storeImage(file)); }

    @GetMapping("/dashboard") public DashboardDto dashboard() { return dashboard.summary(); }
    @GetMapping("/orders") public List<OrderDto> orderList() { return orders.all(); }
    @PostMapping("/orders") public OrderDto createOrder(@Valid @RequestBody CreateOrderRequest request) { return orders.create(request); }
    @PostMapping("/public/orders") public OrderDto createDemoOrder(@Valid @RequestBody CreateOrderRequest request) { return orders.createDemo(request); }
    @GetMapping("/orders/{orderNumber}") public OrderDto getOrder(@PathVariable String orderNumber) { return orders.get(orderNumber); }
    @DeleteMapping("/orders/{orderNumber}") public ResponseEntity<Void> cancelOrder(@PathVariable String orderNumber) { orders.cancel(orderNumber); return ResponseEntity.noContent().build(); }
    @GetMapping("/payments") public List<PaymentDto> paymentList() { return orders.paymentList(); }
    @GetMapping("/orders/{orderNumber}/receipt")
    public ResponseEntity<byte[]> receipt(@PathVariable String orderNumber, @RequestParam(defaultValue="true") boolean download) {
        byte[] pdf = receipts.createPdf(orderNumber);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, (download ? ContentDisposition.attachment() : ContentDisposition.inline()).filename("Kapeng-Barako-" + orderNumber + ".pdf").build().toString())
            .body(pdf);
    }
}
