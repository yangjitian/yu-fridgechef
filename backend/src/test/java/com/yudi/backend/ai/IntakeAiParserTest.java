package com.yudi.backend.ai;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntakeAiParserTest {

    @Mock
    private ObjectProvider<ChatClient> chatClientProvider;

    @Test
    void parseShouldThrowSanitizedAiParseFailedWhenChatClientUnavailable() {
        when(chatClientProvider.getIfAvailable()).thenReturn(null);
        IntakeAiParser parser = new IntakeAiParser(chatClientProvider, "deepseek-chat");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> parser.parse("RECEIPT_TEXT", "西红柿 2个", LocalDate.of(2026, 12, 29)));
        assertEquals(ErrorCode.AI_PARSE_FAILED.getCode(), ex.getCode());
    }
}
