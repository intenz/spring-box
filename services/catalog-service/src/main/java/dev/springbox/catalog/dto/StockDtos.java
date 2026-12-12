package dev.springbox.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public final class StockDtos {

    private StockDtos() {
    }

    public record StockAdjustmentItem(
            @NotNull UUID productId,
            @Min(1) int quantity
    ) {
    }

    public record StockAdjustmentRequest(
            @NotEmpty List<@Valid StockAdjustmentItem> items
    ) {
    }
}
