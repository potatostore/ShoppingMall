package com.shopping_mall_api.dto.likes;

import com.shopping_mall_api.entity.likes.Likes;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public record LikedProductResponseDTO(Long productId, String name, Long price, Long stock, Instant likedAt) {
    public LikedProductResponseDTO(Long productId, String name, Long price, Long stock, LocalDateTime likedAt){
        this(productId, name, price, stock, likedAt != null ? likedAt.toInstant(ZoneOffset.UTC) : null);
    }

    public LikedProductResponseDTO(Likes likes){
        this(likes.getProduct().getProductId(),
             likes.getProduct().getName(),
             likes.getProduct().getPrice(),
             likes.getProduct().getStock(),
             likes.getCreatedAt());
    }
}
