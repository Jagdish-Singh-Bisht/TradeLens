package com.example.tradelens.csv.adapter;

import org.springframework.mock.web.MockMultipartFile;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;


public class LegacyCsvAdapterTest {

    private final LegacyCsvAdapter adapter = new LegacyCsvAdapter();

    @Test
    void shouldRecognizedLegacyCsvFormat() throws Exception {

        String csv = """
                order_id,symbol,exchange,side,quantity,price,executed_at
                ORD-101,RELIANCE,NSE,BUY,10,100,2026-11-27T09:15:00
                """;

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "legacy.csv",
                "text/csv",
                csv.getBytes()
        );

        assertTrue(adapter.supports(file));
    }

    @Test
    void shouldNotRecognizeZerodhaCsvFormat() throws Exception {

        String csv = """
                symbol,trade_id,order_id,trade_type,quantity,price,trade_date,order_execution_time,exchange
                RELIANCE,700001,900001,BUY,10,100,2026-11-27,09:15:00,NSE
                """;

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "zerodha.csv",
                "text/csv",
                csv.getBytes()
        );

        assertFalse(adapter.supports(file));
    }
}
