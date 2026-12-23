package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Модуль расчёта цены заказа. Намеренно почти не покрыт тестами и
 * содержит magic numbers / нечитаемые ветвления скидок - цель для
 * характеризационных тестов (ЛР2) и mutation-testing гейта PIT (ЛР5).
 */
@Component
public class PricingCalculator {

    private static final int BULK_QUANTITY_THRESHOLD = 10;
    private static final BigDecimal BULK_FACTOR = new BigDecimal("0.95");
    private static final BigDecimal VIP_FACTOR = new BigDecimal("0.90");
    private static final BigDecimal WHOLESALE_FACTOR = new BigDecimal("0.85");
    private static final BigDecimal PERCENT_COUPON_FACTOR = new BigDecimal("0.80");
    private static final BigDecimal LARGE_ORDER_THRESHOLD = new BigDecimal("1000");
    private static final BigDecimal LARGE_ORDER_FACTOR = new BigDecimal("0.98");

    public record LineItem(BigDecimal price, int quantity) {
    }

    public BigDecimal calculateOrderTotal(List<LineItem> items, String customerType, String couponCode) {
        BigDecimal subtotal = items.stream().map(PricingCalculator::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discounted = subtotal.multiply(customerFactor(customerType));
        BigDecimal total = applyCoupon(discounted, couponCode).max(BigDecimal.ZERO);
        if (total.compareTo(LARGE_ORDER_THRESHOLD) > 0) {
            total = total.multiply(LARGE_ORDER_FACTOR);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal lineTotal(LineItem item) {
        BigDecimal price = item.price().multiply(BigDecimal.valueOf(item.quantity()));
        return item.quantity() > BULK_QUANTITY_THRESHOLD ? price.multiply(BULK_FACTOR) : price;
    }

    private static BigDecimal customerFactor(String customerType) {
        return switch (customerType) {
            case "vip" -> VIP_FACTOR;
            case "wholesale" -> WHOLESALE_FACTOR;
            case null, default -> BigDecimal.ONE;
        };
    }

    private static BigDecimal applyCoupon(BigDecimal total, String couponCode) {
        return switch (couponCode) {
            case "SAVE10" -> total.subtract(BigDecimal.TEN);
            case "SAVE20PERCENT" -> total.multiply(PERCENT_COUPON_FACTOR);
            case null, default -> total;
        };
    }
}
