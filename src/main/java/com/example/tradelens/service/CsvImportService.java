package com.example.tradelens.service;


import com.example.tradelens.dto.NormalizedExecutionRow;
import com.example.tradelens.csv.adapter.ExecutionCsvAdapter;
import com.example.tradelens.dto.CsvImportReport;
import com.example.tradelens.exception.InvalidCsvException;
import com.example.tradelens.dto.ExecutionCsvRow;
import com.example.tradelens.entity.enums.ExecutionSide;
import com.example.tradelens.entity.Execution;
import com.example.tradelens.entity.BrokerAccount;
import com.example.tradelens.entity.Instrument;
import com.example.tradelens.repository.BrokerAccountRepository;
import com.example.tradelens.repository.ExecutionRepository;
import com.example.tradelens.repository.InstrumentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Comparator;


@Service
@RequiredArgsConstructor
public class CsvImportService {

    private final BrokerAccountRepository brokerAccountRepository;

    private final InstrumentRepository instrumentRepository;

    private final ExecutionRepository executionRepository;

    private final TradeReconstructionService tradeReconstructionService;

    private final List<ExecutionCsvAdapter> csvAdapters;

    @Transactional
    public CsvImportReport importExecutions(Long brokerAccountId,
                                 MultipartFile file,
                                 String username) {

        BrokerAccount brokerAccount = brokerAccountRepository
                .findByIdAndUser_Username(brokerAccountId, username)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Broker account not found"
                ));

        List<CsvImportReport.RowError> errors = new ArrayList<>();
        List<ValidatedRow> validRows = new ArrayList<>();
        Set<String> seenOrderIds = new HashSet<>();
        Set<String> seenTradeIds = new HashSet<>();

        int totalRows = 0;
        int skippedRows = 0;

        try {
            ExecutionCsvAdapter selectedAdapter = null;

            for (ExecutionCsvAdapter adapter : csvAdapters) {
                if (adapter.supports(file)) {
                    selectedAdapter = adapter;
                    break;
                }
            }

            if (selectedAdapter == null) {
                throw new InvalidCsvException(
                        "Unsupported CSV format",
                        null
                );
            }

            List<NormalizedExecutionRow> rows = selectedAdapter.parse(file);

            for (NormalizedExecutionRow normalizedRow : rows) {

                totalRows++;

                long rowNumber = totalRows + 1;

                try {
                    ExecutionCsvRow row = new ExecutionCsvRow(
                            normalizedRow.orderId(),
                            normalizedRow.symbol(),
                            normalizedRow.exchange(),
                            normalizedRow.side(),
                            new BigDecimal(normalizedRow.quantity()),
                            new BigDecimal(normalizedRow.price()),
                            LocalDateTime.parse(normalizedRow.executedAt())
                    );

                    if (row.orderId().isBlank()
                            || row.symbol().isBlank()
                            || row.exchange().isBlank()) {
                        throw new IllegalArgumentException(
                                "Order ID, symbol and exchange are required"
                        );
                    }

                    if (row.quantity().signum() <= 0
                            || row.price().signum() <= 0) {
                        throw new IllegalArgumentException(
                                "Quantity and price must be greater than zero"
                        );
                    }

                    ExecutionSide side = ExecutionSide.valueOf(
                            row.side().toUpperCase(java.util.Locale.ROOT)
                    );

                    Instrument instrument = instrumentRepository
                            .findBySymbolAndExchange(
                                    row.symbol(),
                                    row.exchange()
                            )
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Instrument not found: "
                                            + row.symbol()
                                            + " on "
                                            + row.exchange()
                            ));

                    String brokerTradeId = normalizedRow.brokerTradeId();

                    if(brokerTradeId != null && !brokerTradeId.isBlank()) {

                        if(executionRepository.existsByBrokerAccountAndBrokerTradeId(
                                brokerAccount,
                                brokerTradeId
                        )) {
                            skippedRows++;
                            continue;
                        }

                        if(!seenTradeIds.add(brokerTradeId)) {
                            skippedRows++;
                            continue;
                        }

                    } else {

                        if(executionRepository
                                .findByBrokerAccountAndOrderId(
                                        brokerAccount,
                                        row.orderId()
                                )
                                .isPresent()) {
                            skippedRows++;
                            continue;
                        }

                        if(!seenOrderIds.add(row.orderId())) {
                            skippedRows++;
                            continue;
                        }
                    }

                    validRows.add(new ValidatedRow(
                            rowNumber, row, instrument, side, normalizedRow.brokerTradeId()
                    ));

                } catch (Exception e) {
                    errors.add(new CsvImportReport.RowError(
                            rowNumber,
                            e.getMessage() == null
                                    ? "Invalid CSV row"
                                    : e.getMessage()
                    ));
                }
            }

        } catch (InvalidCsvException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidCsvException(
                    "Failed to read CSV file: " + e.getMessage(), e
            );
        }

        Set<Long> affectedInstrumentIds = new HashSet<>();

        int importedRows = 0;

        validRows.sort(
                Comparator.comparing(
                        validated -> validated.row().executedAt()
                )
        );

        for (ValidatedRow validated : validRows) {

            ExecutionCsvRow row = validated.row();

            Execution execution = new Execution();
            execution.setBrokerAccount(brokerAccount);
            execution.setInstrument(validated.instrument());
            execution.setOrderId(row.orderId());
            execution.setBrokerTradeId(validated.brokerTradeId());
            execution.setSide(validated.side());
            execution.setQuantity(row.quantity());
            execution.setPrice(row.price());
            execution.setExecutedAt(row.executedAt());

            tradeReconstructionService.ensurePositionsInitialized(
                    brokerAccount,
                    validated.instrument().getId()
            );

            executionRepository.save(execution);

            affectedInstrumentIds.add(validated.instrument().getId());

            importedRows++;

        }

        for(Long instrumentId : affectedInstrumentIds) {

            tradeReconstructionService.rebuildTradesAndOpenPositions(
                    brokerAccount,
                    instrumentId
            );
        }

        return new CsvImportReport(
                totalRows,
                importedRows,
                skippedRows,
                errors.size(),
                errors
        );

    }

    private record ValidatedRow(
            long rowNumber,
            ExecutionCsvRow row,
            Instrument instrument,
            ExecutionSide side,
            String brokerTradeId
    ) { }

}
