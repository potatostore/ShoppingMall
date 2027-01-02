package com.shopping_mall_api.service.cart;

import com.shopping_mall_api.dto.cart.CartResponseDTO;
import com.shopping_mall_api.dto.cart.CartUpdateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemCreateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemResponseDTO;
import com.shopping_mall_api.entity.cart.Cart;
import com.shopping_mall_api.entity.cart.CartItem;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.global.config.CheckConfig;
import com.shopping_mall_api.global.exception.AlreadyExistException;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.repository.cart.CartItemRepository;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CartService {
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    @Transactional
    public CartResponseDTO createCart(Long userId){
        CheckConfig.npeCheck(userId, "userId");

        userRepository.findById(userId).orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND , userId + " : Cannot found user"));

        Cart createCart = Cart.builder()
                .userId(userId)
                .build();

        try {
            return new CartResponseDTO(cartRepository.save(createCart));
        } catch (DataIntegrityViolationException e) {
            throw new AlreadyExistException(ErrorCode.CART_ALREADY_EXIST);
        }
    }

    @Transactional
    public CartResponseDTO addCartItemInCart(Long userId, CartItemCreateDTO cartItemCreateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(cartItemCreateDTO, "cartItemCreateDTO");

        // 같은 장바구니의 담기가 겹치면 둘 다 "없는 상품"으로 보고 줄을 따로 만들거나(MySQL에서는 교착) 합계가 덮어써짐
        // → 장바구니 행을 잠가 차례대로 처리
        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CART_NOT_FOUND));

        Product product = productRepository.findById(cartItemCreateDTO.getProductId())
                .orElseThrow(() -> new NotFoundException(ErrorCode.PRODUCT_NOT_FOUND));

        CartItem cartItem = cart.addCartItemInCart(product, cartItemCreateDTO.getQuantity());

        cartItemRepository.save(cartItem);
        cartRepository.save(cart);

        return new CartResponseDTO(cart);
    }

    public List<CartResponseDTO> getCarts(){
        return cartRepository.findAll().stream()
                .peek(Cart::updateTotalCartPrice)
                .map(CartResponseDTO::new).toList();
    }

    public CartResponseDTO getCart(Long userId){
        CheckConfig.npeCheck(userId, "userId");

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CART_NOT_FOUND));

        cart.updateTotalCartPrice();

        return new CartResponseDTO(cart);
    }

    @Transactional
    public CartResponseDTO patchCart(Long userId, CartUpdateDTO cartUpdateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(cartUpdateDTO, "cartUpdateDTO");

        // 담기·다른 수량 수정과 겹쳐 예전 항목 목록 기준으로 totalCartPrice를 덮어쓰지 않도록 행 잠금
        Cart patchCart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CART_NOT_FOUND, "Cannot Found Cart (" + userId + ")"));

        patchCart.patchCart(cartUpdateDTO);

        return new CartResponseDTO(patchCart);
    }

    // 클래스 레벨 readOnly를 따르면 flush가 일어나지 않아 DELETE가 반영되지 않음 (CartServiceTransactionTest)
    @Transactional
    public void deleteCart(Long userId){
        CheckConfig.npeCheck(userId, "userId");

        // 담기와 겹치면 새 cart_item이 끼어들어 fk_cart_item_cart 제약 위반(500)이 나므로 장바구니 행을 먼저 잠금
        Cart deleteCart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CART_NOT_FOUND));

        cartRepository.delete(deleteCart);
    }

    @Transactional
    public void deleteCartItem(Long userId, Long productId){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(productId, "productId");

        // 담기·수량 수정과 겹쳐 합계가 어긋나지 않도록 장바구니 행을 먼저 잠금
        Cart deleteCart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CART_NOT_FOUND, "cannot found cart"));

        deleteCart.deleteCartItem(productId);
    }
}
