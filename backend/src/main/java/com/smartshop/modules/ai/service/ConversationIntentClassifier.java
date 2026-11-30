package com.smartshop.modules.ai.service;

import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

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
        "tìm", "tư vấn", "đánh giá", "nhận xét", "review", "gợi ý", "giới thiệu",
        "mua", "chọn", "nên chọn", "nên mua", "so sánh", "đối chiếu",
        "có bán", "bán không", "giá", "dưới", "trên", "từ", "khoảng"
    );

    private static final List<String> PRODUCT_AND_PRICE_SIGNALS = List.of(
        "sản phẩm", "tai nghe", "điện thoại", "smartphone", "iphone", "samsung",
        "galaxy", "iqoo", "xiaomi", "redmi", "oppo", "vivo", "realme", "pixel",
        "oneplus", "huawei", "ultra", "pro max", "turbo", "macbook", "ipad",
        "tablet", "máy tính bảng", "laptop", "máy tính", "bàn phím", "chuột",
        "màn hình", "loa", "phụ kiện", "sạc", "cáp", "ốp lưng", "đồng hồ",
        "smartwatch", "tivi", "tủ lạnh", "máy giặt", "áo", "quần", "váy",
        "giày", "dép", "balo", "túi xách", "mỹ phẩm", "nước hoa", "gia dụng",
        "nồi", "đèn", "ghế", "bàn", "sách", "đồ chơi", "chiếc", "cái", "mẫu",
        "loại", "vnđ", "vnd", "triệu", "000đ", "000d"
    );

    private static final List<String> COMPARISON_PHRASES = List.of(
        "so sánh", "đối chiếu", "khác nhau", "nên chọn", " vs ", "compare"
    );

    private static final List<String> FOLLOW_UP_SHOPPING_REFERENCES = List.of(
        "còn mẫu nào", "mẫu nào", "loại nào", "chiếc nào", "cái nào", "máy nào",
        "chọn máy nào", "chọn cái nào", "chọn mẫu nào", "nên chọn", "nên mua",
        "chiếc đó", "cái đó", "mẫu đó", "con đó", "sản phẩm đó", "máy đó",
        "chiếc này", "cái này", "mẫu này", "máy này", "sản phẩm này",
        "giá bao nhiêu", "bao nhiêu tiền", "tốt hơn", "rẻ hơn", "đắt hơn",
        "khác không", "còn nữa không", "cái đầu", "cái thứ hai", "cả hai"
    );

    public Intent classify(String message) {
        return classify(message, null);
    }

    public Intent classify(String message, List<AiChatHistoryItem> history) {
        if (message == null || message.isBlank()) {
            return Intent.GENERAL;
        }
        String lower = message.toLowerCase(Locale.ROOT).trim();

        for (String phrase : DIRECT_SHOPPING_PHRASES) {
            if (containsTerm(lower, phrase)) {
                return Intent.SHOPPING;
            }
        }

        boolean hasAction = containsAnyTerm(lower, SHOPPING_ACTION_WORDS);
        boolean hasProductOrPriceSignal = containsAnyTerm(lower, PRODUCT_AND_PRICE_SIGNALS)
            || lower.matches(".*\\b\\d+\\s*(k|tr|triệu|đ|d)\\b.*");

        if (hasAction && hasProductOrPriceSignal) {
            return Intent.SHOPPING;
        }

        if (isFollowUpShoppingReference(lower) && hasRecentShoppingContext(history)) {
            return Intent.SHOPPING;
        }

        return Intent.GENERAL;
    }

    public boolean isFollowUpShoppingReference(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT).trim();
        for (String ref : FOLLOW_UP_SHOPPING_REFERENCES) {
            if (containsTerm(lower, ref)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRecentShoppingContext(List<AiChatHistoryItem> history) {
        if (history == null || history.isEmpty()) {
            return false;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            AiChatHistoryItem item = history.get(i);
            if (item == null || item.getContent() == null || item.getRole() == null) {
                continue;
            }
            if (!"user".equalsIgnoreCase(item.getRole().trim())) {
                continue;
            }
            if (classify(item.getContent()) == Intent.SHOPPING) {
                return true;
            }
            if (!isFollowUpShoppingReference(item.getContent())) {
                return false;
            }
        }
        return false;
    }

    public boolean isComparisonRequest(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        for (String phrase : COMPARISON_PHRASES) {
            if (lower.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAnyTerm(String text, List<String> terms) {
        for (String term : terms) {
            if (containsTerm(text, term)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsTerm(String text, String term) {
        String pattern = "(?iu)(?<!\\p{L})" + Pattern.quote(term.trim()) + "(?!\\p{L})";
        return Pattern.compile(pattern).matcher(text).find();
    }
}
