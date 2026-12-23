package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.order.PricingCalculator.LineItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({
        "regular,   ,             100.00",
        "vip,       ,              90.00",
        "wholesale, ,              85.00",
        "regular,   SAVE10,        90.00",
        "regular,   SAVE20PERCENT, 80.00",
        "vip,       SAVE10,        80.00",
        "wholesale, SAVE20PERCENT, 68.00",
        "unknown,   INVALID,      100.00",
        ",          ,             100.00"
    })
    void appliesCustomerDiscountBeforeCoupon(String type, String coupon, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item("50", 2)), type, coupon);

        assertThat(total).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "9,  90.00",
        "10, 100.00",
        "11, 104.50"
    })
    void appliesBulkDiscountOnlyAboveTenUnits(int quantity, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item("10", quantity)), "regular", null);

        assertThat(total).isEqualTo(expected);
    }

    @Test
    void discountsOnlyQualifyingLinesBeforeApplyingOrderDiscounts() {
        List<LineItem> items = List.of(item("10", 11), item("20", 2));

        assertThat(calculator.calculateOrderTotal(items, "vip", "SAVE10")).isEqualTo(new BigDecimal("120.05"));
    }

    @ParameterizedTest
    @CsvSource({
        "999.99,  ,             999.99",
        "1000.00, ,            1000.00",
        "1000.01, ,             980.01",
        "1010.00, SAVE10,      1000.00",
        "1020.00, SAVE10,       989.80",
        "1250.00, SAVE20PERCENT,1000.00"
    })
    void checksLargeOrderThresholdAfterCoupons(String price, String coupon, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item(price, 1)), "regular", coupon);

        assertThat(total).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "1111.11,  1000.00",
        "1111.115,  980.00",
        "1111.12,   980.01"
    })
    void checksThresholdAfterVipDiscountBeforeRounding(String price, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item(price, 1)), "vip", null);

        assertThat(total).isEqualTo(expected);
    }

    @Test
    void appliesLargeOrderDiscountOnceAfterAllOtherDiscounts() {
        List<LineItem> items = List.of(item("100", 11), item("100", 5));

        BigDecimal total = calculator.calculateOrderTotal(items, "wholesale", "SAVE20PERCENT");

        assertThat(total).isEqualTo(new BigDecimal("1029.59"));
    }

    @Test
    void doesNotCombineQuantitiesAcrossLinesForBulkDiscount() {
        List<LineItem> items = List.of(item("10", 6), item("20", 5));

        assertThat(calculator.calculateOrderTotal(items, "regular", null)).isEqualTo(new BigDecimal("160.00"));
    }

    @Test
    void fixedCouponCanExhaustAnOrderAfterCustomerDiscount() {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item("11", 1)), "vip", "SAVE10");

        assertThat(total).isEqualTo(new BigDecimal("0.00"));
    }

    @ParameterizedTest
    @CsvSource({
        "-1,    ,       0.00",
        "0,     ,       0.00",
        "9.99,  SAVE10, 0.00",
        "10.00, SAVE10, 0.00",
        "10.01, SAVE10, 0.01",
        "1.004, ,       1.00",
        "1.005, ,       1.01"
    })
    void clampsNegativeTotalsAndRoundsHalfUp(String price, String coupon, BigDecimal expected) {
        BigDecimal total = calculator.calculateOrderTotal(List.of(item(price, 1)), "regular", coupon);

        assertThat(total).isEqualTo(expected);
    }

    @Test
    void roundsOnlyOnceAfterSummingAllLines() {
        List<LineItem> items = List.of(item("0.005", 1), item("0.005", 1));

        assertThat(calculator.calculateOrderTotal(items, "regular", null)).isEqualTo(new BigDecimal("0.01"));
    }

    @Test
    void emptyOrderCostsZero() {
        assertThat(calculator.calculateOrderTotal(List.of(), "vip", null)).isEqualTo(new BigDecimal("0.00"));
    }

    private static LineItem item(String price, int quantity) {
        return new LineItem(new BigDecimal(price), quantity);
    }
}
