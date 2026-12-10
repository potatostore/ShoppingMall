package com.shopping_mall_api.dto.product;

import com.shopping_mall_api.dto.product.productDetail.ProductDetailUpdateDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductUpdateDTO {
    @Size(max = 100, message = "Product name must be at most 100 characters")
    private String name;

    @Min(value = 0, message = "product price must not be negative")
    private Long price;

    @Valid
    private List<ProductDetailUpdateDTO> productDetailUpdateDTOList;

    @Min(value = 0, message = "product stock must not be negative")
    private Long stock;
}
