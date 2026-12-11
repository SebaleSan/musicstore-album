package com.duoc.album.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record StockDecreaseRequest(

        @NotEmpty(message = "Debe indicar al menos un álbum")
        List<@NotNull(message = "El ítem es obligatorio") @Valid StockItem> items) {
}
