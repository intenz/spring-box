package dev.springbox.catalog.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "product_media")
public class ProductMediaEntity {

    @Id
    private UUID id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "s3_key", nullable = false, length = 512)
    private String s3Key;

    @Column(nullable = false, length = 1024)
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 16)
    private MediaType mediaType;

    @Column(name = "is_main", nullable = false)
    private boolean main;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected ProductMediaEntity() {
    }

    public ProductMediaEntity(
            UUID id,
            UUID productId,
            String s3Key,
            String url,
            MediaType mediaType,
            boolean main,
            int sortOrder
    ) {
        this.id = id;
        this.productId = productId;
        this.s3Key = s3Key;
        this.url = url;
        this.mediaType = mediaType;
        this.main = main;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public String getS3Key() { return s3Key; }
    public String getUrl() { return url; }
    public MediaType getMediaType() { return mediaType; }
    public boolean isMain() { return main; }
    public void setMain(boolean main) { this.main = main; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
