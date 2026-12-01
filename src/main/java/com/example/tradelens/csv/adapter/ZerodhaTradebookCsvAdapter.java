package com.example.tradelens.csv.adapter;


import com.example.tradelens.dto.NormalizedExecutionRow;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.CSVParser;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;


import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;


@Component
public class ZerodhaTradebookCsvAdapter implements ExecutionCsvAdapter {

    @Override
    public boolean supports(MultipartFile file) throws IOException {

        try (
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                file.getInputStream(),
                                StandardCharsets.UTF_8
                        )
                );

                CSVParser parser = CSVFormat.DEFAULT
                        .builder()
                        .setHeader()
                        .setSkipHeaderRecord(true)
                        .get()
                        .parse(reader)
        ) {
            return parser.getHeaderMap().keySet().containsAll(
                    Set.of(
                            "trade_id",
                            "order_id",
                            "symbol",
                            "exchange",
                            "trade_type",
                            "quantity",
                            "price",
                            "trade_date",
                            "order_execution_time"
                    )
            );
        }
    }

    @Override
    public List<NormalizedExecutionRow> parse(MultipartFile file) throws IOException {

        List<NormalizedExecutionRow> rows = new ArrayList<>();

        try (
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                file.getInputStream(),
                                StandardCharsets.UTF_8
                        )
                );

                CSVParser parser = CSVFormat.DEFAULT
                        .builder()
                        .setHeader()
                        .setSkipHeaderRecord(true)
                        .get()
                        .parse(reader)

        ) {
            for(CSVRecord record : parser) {

                String executedAt = record.get("trade_date").trim()
                        + "T"
                        + record.get("order_execution_time").trim();

                rows.add(new NormalizedExecutionRow(
                        record.get("trade_id").trim(),
                        record.get("order_id").trim(),
                        record.get("symbol").trim(),
                        record.get("exchange").trim(),
                        record.get("trade_type").trim(),
                        record.get("quantity").trim(),
                        record.get("price").trim(),
                        executedAt
                ));
            }
        }

        return rows;
    }
}



// intentionally ignore fields such as isin, segment, series, and auction for this MVP.
