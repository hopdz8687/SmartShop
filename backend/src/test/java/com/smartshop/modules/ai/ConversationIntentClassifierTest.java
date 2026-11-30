package com.smartshop.modules.ai;

import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import com.smartshop.modules.ai.service.ConversationIntentClassifier;
import com.smartshop.modules.ai.service.ConversationIntentClassifier.Intent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationIntentClassifierTest {

    private final ConversationIntentClassifier classifier = new ConversationIntentClassifier();

    @Test
    void classifiesGeneralConversationMessages() {
        assertThat(classifier.classify("Xin chào")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("Bạn yêu mình không?")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("Hôm nay bạn thế nào?")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("Xin chào Hợp AI, hôm nay bạn thế nào?")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("Mình đang học Java, giải thích OOP giúp mình.")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("Bạn nghĩ sao về tình yêu?")).isEqualTo(Intent.GENERAL);
        assertThat(classifier.classify("So sánh OOP và Functional Programming trong Java")).isEqualTo(Intent.GENERAL);
    }

    @Test
    void classifiesShoppingEvaluationComparisonAndBudgetMessages() {
        assertThat(classifier.classify("Đánh giá giúp mình Samsung S24 Ultra")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("So sánh iQOO Z9 Turbo và Samsung S24 Ultra")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.isComparisonRequest("So sánh iQOO Z9 Turbo và Samsung S24 Ultra")).isTrue();
        assertThat(classifier.classify("Tìm điện thoại dưới 10 triệu")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("Tìm tai nghe Bluetooth dưới 500.000đ.")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("So sánh hai chiếc điện thoại này.")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("Tư vấn giúp mình mẫu áo thun giá tốt")).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("SmartShop có bán bàn phím cơ không?")).isEqualTo(Intent.SHOPPING);
    }

    @Test
    void classifiesFollowUpShoppingQuestionsUsingSessionHistory() {
        List<AiChatHistoryItem> shoppingHistory = List.of(
            new AiChatHistoryItem("user", "Tìm tai nghe Bluetooth dưới 500.000đ"),
            new AiChatHistoryItem("assistant", "Mình gợi ý Tai nghe Alpha giá 250.000đ.")
        );

        assertThat(classifier.classify("Còn mẫu nào tốt hơn không?", shoppingHistory)).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("Chiếc đó giá bao nhiêu?", shoppingHistory)).isEqualTo(Intent.SHOPPING);
        assertThat(classifier.classify("Chọn máy nào?", shoppingHistory)).isEqualTo(Intent.SHOPPING);

        // Switching topic to general conversation still routes to GENERAL
        assertThat(classifier.classify("Cảm ơn, giải thích OOP giúp mình", shoppingHistory)).isEqualTo(Intent.GENERAL);

        // Empty history (new session) does not assume shopping context for vague follow-up
        assertThat(classifier.classify("Còn mẫu nào tốt hơn không?", List.of())).isEqualTo(Intent.GENERAL);
    }
}
