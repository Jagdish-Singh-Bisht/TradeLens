package com.example.tradelens.dto;

public record NormalizedExecutionRow(
        String brokerTradeId,
        String orderId,
        String symbol,
        String exchange,
        String side,
        String quantity,
        String price,
        String executedAt
        ) {
}
