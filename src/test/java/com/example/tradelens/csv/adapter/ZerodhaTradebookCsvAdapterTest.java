package com.example.tradelens.csv.adapter;


import com.example.tradelens.dto.NormalizedExecutionRow;
import org.springframework.mock.web.MockMultipartFile;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;


public class ZerodhaTradebookCsvAdapterTest {

    private final ZerodhaTradebookCsvAdapter adapter = new ZerodhaTradebookCsvAdapter();

    @Test
    void shouldParseAllFillsAndPreserveTradeIds() throws Exception {

        try (InputStream inputStream = getClass()
                .getResourceAsStream("/csv/zerodha-tradebook-sample.csv")
        ) {

            assertNotNull(inputStream, "Sample CSV file not found");

            MockMultipartFile file = new MockMultipartFile(
                    "file",
                    "zerodha-tradebook-sample.csv",
                    "text/csv",
                    inputStream
            );

            assertTrue(adapter.supports(file));

            List<NormalizedExecutionRow> rows = adapter.parse(file);

            assertEquals(5, rows.size());

            Set<String> tradeIds = rows.stream()
                    .map(NormalizedExecutionRow::brokerTradeId)
                    .collect(Collectors.toSet());

            assertEquals(5, tradeIds.size());

            long buyFills = rows.stream()
                    .filter(row -> row.side().equals("BUY"))
                    .count();

            long sellFills = rows.stream()
                    .filter(row -> row.side().equals("SELL"))
                    .count();

            assertEquals(3, buyFills);
            assertEquals(2, sellFills);

            assertEquals("900001", rows.get(0).orderId());
            assertEquals("900001", rows.get(1).orderId());
            assertEquals("900001", rows.get(2).orderId());

            assertEquals("700001", rows.get(0).brokerTradeId());
            assertEquals("700002", rows.get(1).brokerTradeId());
            assertEquals("700003", rows.get(2).brokerTradeId());

            assertEquals("RELIANCE", rows.get(0).symbol());
            assertEquals("2026-11-27T09:15:02",
                    rows.get(0).executedAt());

        }

    }

}
