package com.bookshop.agent.web;


import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.UUID;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.PROPERTY,
        property = "status")
@JsonSubTypes({
        @JsonSubTypes.Type(value = AssistantMessageResponse.class, name = "COMPLETED"),
        @JsonSubTypes.Type(value = BookSelectionResponse.class, name = "AWAITING_BOOK_SELECTION"),
        @JsonSubTypes.Type(value = OrderConfirmationResponse.class, name = "AWAITING_CONFIRMATION")
})
public sealed interface AgentResponse permits
        AssistantMessageResponse,
        BookSelectionResponse,
        OrderConfirmationResponse {

    UUID conversationId();
}
