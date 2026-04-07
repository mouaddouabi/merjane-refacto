package com.nimbleways.springboilerplate.services.implementations;

import com.nimbleways.springboilerplate.dto.product.ProcessOrderResponse;
import com.nimbleways.springboilerplate.entities.Order;
import com.nimbleways.springboilerplate.entities.Product;
import com.nimbleways.springboilerplate.enums.ProductTypeEnum;
import com.nimbleways.springboilerplate.repositories.OrderRepository;
import com.nimbleways.springboilerplate.utils.Annotations.UnitTest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(SpringExtension.class)
@UnitTest
public class OrderServiceTests {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductService productService;

    @InjectMocks
    private OrderService orderService;

    private Product product(ProductTypeEnum type) {
        return new Product(1L, 10, 5, type, "Product", null, null, null);
    }

    private Order orderWith(Product... products) {
        Order order = new Order();
        order.setId(42L);
        order.setItems(Set.of(products));
        return order;
    }

    @Test
    void processOrder_orderNotFound_shouldThrowException() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> orderService.processOrder(99L));
    }

    @Test
    void processOrder_found_shouldReturnResponseWithOrderId() {
        Order order = orderWith(product(ProductTypeEnum.NORMAL));
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        ProcessOrderResponse response = orderService.processOrder(42L);

        assertEquals(42L, response.id());
    }

    @Test
    void processOrder_normalProduct_shouldDelegateToHandleNormal() {
        Product p = product(ProductTypeEnum.NORMAL);
        Order order = orderWith(p);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        orderService.processOrder(42L);

        verify(productService).processNormalProduct(p);
        verify(productService, never()).processSeasonalProduct(any());
        verify(productService, never()).processExpirableProduct(any());
    }

    @Test
    void processOrder_seasonalProduct_shouldDelegateToHandleSeasonal() {
        Product p = product(ProductTypeEnum.SEASONAL);
        Order order = orderWith(p);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        orderService.processOrder(42L);

        verify(productService).processSeasonalProduct(p);
        verify(productService, never()).processNormalProduct(any());
        verify(productService, never()).processExpirableProduct(any());
    }

    @Test
    void processOrder_expirableProduct_shouldDelegateToHandleExpirable() {
        Product p = product(ProductTypeEnum.EXPIRABLE);
        Order order = orderWith(p);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        orderService.processOrder(42L);

        verify(productService).processExpirableProduct(p);
        verify(productService, never()).processNormalProduct(any());
        verify(productService, never()).processSeasonalProduct(any());
    }

    /**
     * Commande avec plusieurs produits de types différents → chaque handler appelé une fois.
     */
    @Test
    void processOrder_multipleProductTypeEnums_shouldDispatchEachCorrectly() {
        Product normal = new Product(1L, 10, 5, ProductTypeEnum.NORMAL, "Cable", null, null, null);
        Product seasonal = new Product(2L, 5, 3, ProductTypeEnum.SEASONAL, "Watermelon", null, null, null);
        Product expirable = new Product(3L, 2, 8, ProductTypeEnum.EXPIRABLE, "Butter", null, null, null);

        Order order = orderWith(normal, seasonal, expirable);
        when(orderRepository.findById(42L)).thenReturn(Optional.of(order));

        orderService.processOrder(42L);

        verify(productService).processNormalProduct(normal);
        verify(productService).processSeasonalProduct(seasonal);
        verify(productService).processExpirableProduct(expirable);
    }
}
