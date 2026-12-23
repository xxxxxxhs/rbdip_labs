package com.rbdip.bookstore.purchase;

public interface PurchaseLookup {

    boolean hasPurchased(Long productId, String customerName);
}
