package com.smartshop.modules.ai.service;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Lightweight deterministic intent classifier for routing /api/v1/ai/chat
 * between General Conversation and SmartShop Shopping Assistant.
 */
@Component
public class ConversationIntentClassifier {

    public enum Intent {
        GENERAL,
        SHOPPING
    }

    private static final List<String> DIRECT_SHOPPING_PHRASES = List.of(
        "mua sắm", "cần mua", "muốn mua", "tìm mua", "tư vấn mua", "đặt mua",
        "gợi ý sản phẩm", "tìm sản phẩm", "tìm kiếm sản phẩm", "sản phẩm nào",
        "mặt hàng", "catalog", "smartshop có bán", "cửa hàng nào", "gian hàng",
        "còn hàng", "hết hàng", "giá bao nhiêu", "tầm giá", "khoảng giá",
        "ngân sách", "rẻ nhất", "đắt nhất", "bán chạy", "giảm giá", "khuyến mãi",
        "so sánh sản phẩm", "so sánh giá"
    );

    private static final List<String> SHOPPING_ACTION_WORDS = List.of(
        "tìm", "tư vấn", "gợi ý", "giới thiệu", "mua", "chọn", "so sánh",
        "có bán", "bán không", "giá", "dưới", "trên", "từ", "khoảng"
    );

    private static final List<String> PRODUCT_AND_PRICE_SIGNALS = List.of(
        "sản phẩm", "tai nghe", "điện thoại", "smartphone", "iphone", "samsung",
        "laptop", "máy tính", "bàn phím", "chuột", "màn hình", "loa", "phụ kiện",
        "sạc", "cáp", "ốp lưng", "đồng hồ", "áo", "quần", "váy", "giày", "dép",
        "balo", "túi xách", "mỹ phẩm", "nước hoa", "gia dụng", "nồi", "đèn",
        "ghế", "bàn", "sách", "đồ chơi", "chiếc", "cái", "mẫu", "loại",
        "vnđ", "vnd", "triệu", "000đ", "000d"
    );

    public Intent classify(String message) {
        if (message == null || message.isBlank()) {
            return Intent.GENERAL;
        }
        String lower = message.toLowerCase(Locale.ROOT).trim();

        for (String phrase : DIRECT_SHOPPING_PHRASES) {
            if (lower.contains(phrase)) {
                return Intent.SHOPPING;
            }
        }

        boolean hasAction = containsAny(lower, SHOPPING_ACTION_WORDS);
        boolean hasProductOrPriceSignal = containsAny(lower, PRODUCT_AND_PRICE_SIGNALS)
            || lower.matches(".*\\b\\d+\\s*(k|tr|triệu|đ|d)\\b.*");

        if (hasAction && hasProductOrPriceSignal) {
            return Intent.SHOPPING;
        }

        return Intent.GENERAL;
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
