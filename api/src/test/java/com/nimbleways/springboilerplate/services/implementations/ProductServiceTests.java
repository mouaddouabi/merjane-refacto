package com.nimbleways.springboilerplate.services.implementations;

import com.nimbleways.springboilerplate.entities.Product;
import com.nimbleways.springboilerplate.enums.ProductTypeEnum;
import com.nimbleways.springboilerplate.repositories.ProductRepository;
import com.nimbleways.springboilerplate.utils.Annotations.UnitTest;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(SpringExtension.class)
@UnitTest
public class ProductServiceTests {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ProductService productService;


    private Product normalProduct(int leadTime, int available) {
        return new Product(1L, leadTime, available, ProductTypeEnum.NORMAL, "USB Cable", null, null, null);
    }

    private Product seasonalProduct(int leadTime, int available, LocalDate seasonStart, LocalDate seasonEnd) {
        return new Product(2L, leadTime, available, ProductTypeEnum.SEASONAL, "Watermelon", null, seasonStart, seasonEnd);
    }

    private Product expirableProduct(int leadTime, int available, LocalDate expiryDate) {
        return new Product(3L, leadTime, available, ProductTypeEnum.EXPIRABLE, "Butter", expiryDate, null, null);
    }

    // =========================================================================
    // NORMAL
    // =========================================================================

    @Nested
    class NormalProductTests {

        /**
         * Stock disponible → décrémente et sauvegarde. Aucune notification.
         */
        @Test
        void withStock_shouldDecrementAndSave() {
            Product product = normalProduct(10, 5);
            when(productRepository.save(product)).thenReturn(product);

            productService.processNormalProduct(product);

            assertEquals(4, product.getAvailable());
            verify(productRepository).save(product);
        }

        /**
         * Stock = 1 (limite basse) → décrémente à 0.
         */
        @Test
        void withExactlyOneInStock_shouldDecrementToZero() {
            Product product = normalProduct(10, 1);
            when(productRepository.save(product)).thenReturn(product);

            productService.processNormalProduct(product);

            assertEquals(0, product.getAvailable());
            verify(productRepository).save(product);
        }

        /**
         * Rupture de stock → notifie le délai, sauvegarde, ne décrémente pas.
         */
        @Test
        void outOfStock_shouldNotifyDelayAndSave() {
            Product product = normalProduct(15, 0);
            when(productRepository.save(product)).thenReturn(product);

            productService.processNormalProduct(product);

            assertEquals(0, product.getAvailable());
            verify(notificationService).sendDelayNotification(15, "USB Cable");
            verify(productRepository).save(product);
        }
    }

    // =========================================================================
    // SEASONAL
    // =========================================================================

    @Nested
    class SeasonalProductTests {

        /**
         * En saison + stock → décrémente et sauvegarde. Aucune notification.
         */
        @Test
        void inSeason_withStock_shouldDecrementAndSave() {
            Product product = seasonalProduct(5, 10,
                    LocalDate.now().minusDays(10),
                    LocalDate.now().plusDays(30));
            when(productRepository.save(product)).thenReturn(product);

            productService.processSeasonalProduct(product);

            assertEquals(9, product.getAvailable());
            verify(productRepository).save(product);
            verify(notificationService, never()).sendOutOfStockNotification(anyString());
            verify(notificationService, never()).sendDelayNotification(anyInt(), anyString());
        }

        @Test
        void inSeason_outOfStock_leadTimeWithinSeason_shouldNotifyDelay() {
            Product product = seasonalProduct(5, 0,
                    LocalDate.now().minusDays(10),
                    LocalDate.now().plusDays(30));
            when(productRepository.save(product)).thenReturn(product);

            productService.processSeasonalProduct(product);

            verify(notificationService).sendDelayNotification(5, "Watermelon");
            verify(notificationService, never()).sendOutOfStockNotification(anyString());
        }

        /**
         * En saison + rupture + leadTime dépasse exactement la fin de saison → out-of-stock.
         */
        @Test
        void inSeason_outOfStock_leadTimeExceedsSeason_shouldNotifyOutOfStock() {
            // Saison se termine dans 20 jours, leadTime = 21 → dépasse
            Product product = seasonalProduct(21, 0,
                    LocalDate.now().minusDays(10),
                    LocalDate.now().plusDays(20));
            when(productRepository.save(product)).thenReturn(product);

            productService.processSeasonalProduct(product);

            verify(notificationService).sendOutOfStockNotification("Watermelon");
            assertEquals(0, product.getAvailable());
            verify(notificationService, never()).sendDelayNotification(anyInt(), anyString());
        }

        /**
         * En saison + rupture + leadTime = exactement la durée restante → délai (pas dépassement).
         */
        @Test
        void inSeason_outOfStock_leadTimeExactlyAtSeasonEnd_shouldNotifyDelay() {
            // Saison se termine dans 20 jours, leadTime = 20 → today + 20 = endDate, pas après
            Product product = seasonalProduct(20, 0,
                    LocalDate.now().minusDays(10),
                    LocalDate.now().plusDays(20));
            when(productRepository.save(product)).thenReturn(product);

            productService.processSeasonalProduct(product);

            verify(notificationService).sendDelayNotification(20, "Watermelon");
            verify(notificationService, never()).sendOutOfStockNotification(anyString());
        }

        @Test
        void afterSeason_shouldNotifyOutOfStockAndMarkUnavailable() {
            Product product = seasonalProduct(5, 10,
                    LocalDate.now().minusDays(60),
                    LocalDate.now().minusDays(1));
            when(productRepository.save(product)).thenReturn(product);

            productService.processSeasonalProduct(product);

            verify(notificationService).sendOutOfStockNotification("Watermelon");
            assertEquals(0, product.getAvailable());
            verify(productRepository).save(product);
            verify(notificationService, never()).sendDelayNotification(anyInt(), anyString());
        }
    }

    // =========================================================================
    // EXPIRABLE
    // =========================================================================

    @Nested
    class ExpirableProductTests {

        @Test
        void withStock_notExpired_shouldDecrementAndSave() {
            Product product = expirableProduct(5, 3, LocalDate.now().plusDays(10));
            when(productRepository.save(product)).thenReturn(product);

            productService.processExpirableProduct(product);

            assertEquals(2, product.getAvailable());
            verify(productRepository).save(product);
        }

        @Test
        void withOneInStock_expiringTomorrow_shouldDecrementToZero() {
            Product product = expirableProduct(5, 1, LocalDate.now().plusDays(1));
            when(productRepository.save(product)).thenReturn(product);

            productService.processExpirableProduct(product);

            assertEquals(0, product.getAvailable());
        }

        @Test
        void expiredToday_shouldNotifyAndMarkOutOfStock() {
            LocalDate today = LocalDate.now();
            Product product = expirableProduct(5, 3, today);
            when(productRepository.save(product)).thenReturn(product);

            productService.processExpirableProduct(product);

            assertEquals(0, product.getAvailable());
            verify(notificationService).sendExpirationNotification("Butter", today);
            verify(productRepository).save(product);
        }


        @Test
        void expiredYesterday_withStock_shouldNotifyAndMarkOutOfStock() {
            LocalDate yesterday = LocalDate.now().minusDays(1);
            Product product = expirableProduct(5, 5, yesterday);
            when(productRepository.save(product)).thenReturn(product);

            productService.processExpirableProduct(product);

            assertEquals(0, product.getAvailable());
            verify(notificationService).sendExpirationNotification("Butter", yesterday);
            verify(productRepository).save(product);
        }

        @Test
        void expiredYesterday_outOfStock_shouldStillNotify() {
            LocalDate yesterday = LocalDate.now().minusDays(1);
            Product product = expirableProduct(5, 0, yesterday);
            when(productRepository.save(product)).thenReturn(product);

            productService.processExpirableProduct(product);

            assertEquals(0, product.getAvailable());
            verify(notificationService).sendExpirationNotification("Butter", yesterday);
            verify(productRepository).save(product);
        }

        @Test
        void outOfStock_notExpired_shouldDoNothing() {
            Product product = expirableProduct(5, 0, LocalDate.now().plusDays(5));

            when(productRepository.save(product)).thenReturn(product);
            productService.processExpirableProduct(product);

            assertEquals(0, product.getAvailable());
        }
    }
}
