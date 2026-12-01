package com.example.tradelens.csv.adapter;


import com.example.tradelens.dto.NormalizedExecutionRow;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;


@Component
public class LegacyCsvAdapter implements ExecutionCsvAdapter {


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
                          "order_id",
                          "symbol",
                          "exchange",
                          "side",
                          "quantity",
                          "price",
                          "executed_at"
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
                rows.add(new NormalizedExecutionRow(
                        null,
                        record.get("order_id").trim(),
                        record.get("symbol").trim(),
                        record.get("exchange").trim(),
                        record.get("side").trim(),
                        record.get("quantity").trim(),
                        record.get("price").trim(),
                        record.get("executed_at").trim()
                ));
            }
        }

        return rows;
    }
}
