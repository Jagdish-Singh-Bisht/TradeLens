package com.example.tradelens.service;



import com.example.tradelens.entity.BrokerAccount;
import com.example.tradelens.entity.Trade;
import com.example.tradelens.entity.Execution;
import com.example.tradelens.entity.enums.ExecutionSide;
import com.example.tradelens.repository.ExecutionRepository;
import com.example.tradelens.repository.TradeRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

import java.util.Queue;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;


@Service
public class TradeReconstructionService  {

    private final Map<PositionKey, Queue<OpenPosition>> openPositions = new HashMap<>();

    private final TradeRepository tradeRepository;

    private final ExecutionRepository executionRepository;

    private final Set<PositionKey> initializedPositions = new HashSet<>();

    public TradeReconstructionService(TradeRepository tradeRepository,
                                      ExecutionRepository executionRepository) {

        this.tradeRepository = tradeRepository;
        this.executionRepository = executionRepository;
    }

    public void processExecution(Execution execution) {

        PositionKey key = new PositionKey(
                execution.getBrokerAccount().getId(),
                execution.getInstrument().getId()
        );

        Queue<OpenPosition> existingQueue = openPositions.get(key);

        Queue<OpenPosition> queue = copyQueue(
                existingQueue != null ? existingQueue : new LinkedList<>()
        );

        if(execution.getSide() == ExecutionSide.BUY) {
            invalidatePositionsOnRollback(key);
            queue.add(new OpenPosition(execution));
            openPositions.put(key, queue);
        }

        else if(execution.getSide() == ExecutionSide.SELL) {

            if(queue.isEmpty()) {
                throw new IllegalStateException(
                        "Cannot process SELL without an open position"
                );
            }

            BigDecimal remainingSellQuantity = execution.getQuantity();

            BigDecimal availableBuyQuantity = queue.stream()
                    .map(OpenPosition::getRemainingQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if(remainingSellQuantity.compareTo(availableBuyQuantity) > 0) {
                throw new IllegalStateException(
                        "Sell quantity exceeds available open position"
                );
            }

            BigDecimal totalMatchedQuantity = BigDecimal.ZERO;
            BigDecimal totalEntryValue = BigDecimal.ZERO;
            BigDecimal totalProfitLoss = BigDecimal.ZERO;

            LocalDateTime entryTime = null;

            while (remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0
                    && !queue.isEmpty()) {

                OpenPosition position = queue.peek();

                if(entryTime == null) {
                    entryTime = position.getExecution().getExecutedAt();
                }

                BigDecimal matchedQuantity = position.getRemainingQuantity()
                        .min(remainingSellQuantity);

                totalMatchedQuantity = totalMatchedQuantity.add(matchedQuantity);

                BigDecimal matchedEntryValue = position.getExecution().getPrice()
                        .multiply(matchedQuantity);

                totalEntryValue = totalEntryValue.add(matchedEntryValue);

                BigDecimal matchedProfitLoss = execution.getPrice() // SELL/exit price
                        .subtract(position.getExecution().getPrice()) // BUY/entry price
                        .multiply(matchedQuantity);

                totalProfitLoss = totalProfitLoss.add(matchedProfitLoss);

                BigDecimal remainingBuyQuantity = position.getRemainingQuantity()
                        .subtract(matchedQuantity);

                position.reduceQuantity(matchedQuantity);

                remainingSellQuantity = remainingSellQuantity
                        .subtract(matchedQuantity);

                if(remainingBuyQuantity.compareTo(BigDecimal.ZERO) == 0) {
                    queue.poll();
                }
            }

            if(remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0) {
                throw new IllegalStateException(
                        "SELL quantity exceeds available open position"
                );
            }

            BigDecimal averageEntryPrice = totalEntryValue.divide(
                    totalMatchedQuantity,
                    2,
                    RoundingMode.HALF_UP
            );

            Trade trade = new Trade();

            trade.setInstrument(execution.getInstrument());
            trade.setBrokerAccount(execution.getBrokerAccount());
            trade.setClosingExecution(execution);
            trade.setQuantity(totalMatchedQuantity);
            trade.setEntryPrice(averageEntryPrice);
            trade.setExitPrice(execution.getPrice());
            trade.setEntryTime(entryTime);
            trade.setExitTime(execution.getExecutedAt());
            trade.setProfitLoss(totalProfitLoss);

            tradeRepository.save(trade);

            if(queue.isEmpty()) {
                openPositions.remove(key);
            } else {
                openPositions.put(key, queue);
            }

        }

    }

    public void rebuildOpenPositions(BrokerAccount brokerAccount, Long instrumentId) {

        PositionKey key = new PositionKey(
                brokerAccount.getId(),
                instrumentId
        );

        Queue<OpenPosition> queue = new LinkedList<>();

        List<Execution> executions = executionRepository
                .findByBrokerAccountAndInstrument_Id(
                        brokerAccount,
                        instrumentId,
                        Sort.by(
                                Sort.Order.asc("executedAt"),
                                Sort.Order.asc("id")
                        )
                );

        for(Execution execution : executions) {

            if (execution.getSide() == ExecutionSide.BUY ) {
                queue.add(new OpenPosition(execution));
            }
            else if (execution.getSide() == ExecutionSide.SELL ) {
                BigDecimal remainingSellQuantity = execution.getQuantity();

                while (remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0
                        && !queue.isEmpty() ) {

                    OpenPosition position = queue.peek();

                    BigDecimal matchedQuantity = position.getRemainingQuantity()
                            .min(remainingSellQuantity);

                    position.reduceQuantity(matchedQuantity);

                    remainingSellQuantity = remainingSellQuantity
                            .subtract(matchedQuantity);

                    if (position.getRemainingQuantity()
                            .compareTo(BigDecimal.ZERO) == 0) {

                        queue.poll();
                    }
                }

                if(remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0) {

                    throw new IllegalStateException(
                            "Cannot rebuild positions: SELL quantity exceeds "
                            + "available BUY quantity for execution"
                            + execution.getId()
                    );
                }

            }
        }

        if(queue.isEmpty()) {
            openPositions.remove(key);
        } else {
            openPositions.put(key, queue);
        }

        initializedPositions.add(key);

        System.out.println(
                "REBUILD: key=" + key
                        + ", remaining open quantity="
                        + queue.stream()
                        .map(OpenPosition::getRemainingQuantity)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
        );

    }

    @Transactional
    public void rebuildTradesAndOpenPositions(BrokerAccount brokerAccount, Long instrumentId) {

        PositionKey key = new PositionKey(
                brokerAccount.getId(),
                instrumentId
        );

        List<Execution> executions = executionRepository
                .findByBrokerAccountAndInstrument_Id(
                        brokerAccount,
                        instrumentId,
                        Sort.by(
                                Sort.Order.asc("executedAt"),
                                Sort.Order.asc("id")
                        )
                );

        Queue<OpenPosition> openPositions = new LinkedList<>();

        List<ReconstructedTrade> reconstructedTrades = new ArrayList<>();

        for(Execution execution : executions) {

            if(execution.getSide() == ExecutionSide.BUY) {
                openPositions.add(new OpenPosition(execution));
            }

            else if (execution.getSide() == ExecutionSide.SELL) {

                BigDecimal remainingSellQuantity = execution.getQuantity();
                BigDecimal totalMatchedQuantity = BigDecimal.ZERO;
                BigDecimal totalEntryValue = BigDecimal.ZERO;
                BigDecimal totalProfitLoss = BigDecimal.ZERO;
                LocalDateTime entryTime = null;

                while(remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0
                    && !openPositions.isEmpty()) {

                    OpenPosition position = openPositions.peek();

                    BigDecimal matchedQuantity = remainingSellQuantity.min(
                            position.getRemainingQuantity()
                    );

                    if(entryTime == null) {
                        entryTime = position.getExecution().getExecutedAt();
                    }

                    BigDecimal entryValue = matchedQuantity.multiply(
                            position.getExecution().getPrice()
                    );

                    BigDecimal profitLoss = matchedQuantity.multiply(
                            execution.getPrice().subtract(
                                    position.getExecution().getPrice()
                            )
                    );

                    totalMatchedQuantity = totalMatchedQuantity.add(matchedQuantity);
                    totalEntryValue = totalEntryValue.add(entryValue);
                    totalProfitLoss = totalProfitLoss.add(profitLoss);

                    remainingSellQuantity = remainingSellQuantity.subtract(matchedQuantity);

                    position.consume(matchedQuantity);

                    if(position.getRemainingQuantity().compareTo(BigDecimal.ZERO) == 0) {
                        openPositions.poll();
                    }

                }

                if(remainingSellQuantity.compareTo(BigDecimal.ZERO) > 0) {
                    throw new IllegalStateException(
                            "Insufficient BUY quantity for SELL execution ID: " + execution.getId()
                    );
                }

                BigDecimal averageEntryPrice = totalEntryValue.divide(
                        totalMatchedQuantity,
                        2,
                        RoundingMode.HALF_UP
                );

                reconstructedTrades.add(new ReconstructedTrade(
                        execution,
                        totalMatchedQuantity,
                        averageEntryPrice,
                        execution.getPrice(),
                        entryTime,
                        execution.getExecutedAt(),
                        totalProfitLoss
                ));

            }
        }

        List<Trade> existingTrades = tradeRepository
                .findByBrokerAccountAndInstrument_Id(
                        brokerAccount,
                        instrumentId
                );

        Map<Long, Trade> existingTradesByClosingExecution = new HashMap<>();

        for(Trade trade : existingTrades) {

            if(trade.getClosingExecution() == null) {
                throw new IllegalStateException(
                        "Existing trade " + trade.getId() + " has no closing execution linked"
                );
            }

            Long closingExecutionId = trade.getClosingExecution().getId();

            Trade previous = existingTradesByClosingExecution.put(
                    closingExecutionId,
                    trade
            );

            if(previous != null) {
                throw new IllegalStateException(
                        "Multiple trades linked to closing execution " + closingExecutionId
                );
            }

        }

        for(ReconstructedTrade reconstructedTrade : reconstructedTrades) {

            Long closingExecutionId = reconstructedTrade
                    .closingExecution().getId();

            Trade trade = existingTradesByClosingExecution
                    .remove(closingExecutionId);

            if(trade == null) {
                trade = new Trade();
                trade.setBrokerAccount(brokerAccount);
                trade.setInstrument(
                        reconstructedTrade.closingExecution().getInstrument()
                );
                trade.setClosingExecution(
                        reconstructedTrade.closingExecution()
                );
            }

            trade.setQuantity(reconstructedTrade.quantity());
            trade.setEntryPrice(reconstructedTrade.entryPrice());
            trade.setExitPrice(reconstructedTrade.exitPrice());
            trade.setEntryTime(reconstructedTrade.entryTime());
            trade.setExitTime(reconstructedTrade.exitTime());
            trade.setProfitLoss(reconstructedTrade.profitLoss());

            tradeRepository.save(trade);

        }

        if(!existingTradesByClosingExecution.isEmpty()) {
            throw new IllegalStateException(
                    "Some existing trades could not be matched during replay."
                            + "Unmatched trade IDs: "
                            + existingTradesByClosingExecution.values()
                            .stream()
                            .map(Trade::getId)
                            .toList()
            );
        }

        invalidatePositionsOnRollback(key);

        this.openPositions.put(key, openPositions);

        initializedPositions.add(key);

    }

    public void ensurePositionsInitialized(BrokerAccount brokerAccount, Long instrumentId) {

        PositionKey key = new PositionKey(
                brokerAccount.getId(),
                instrumentId
        );

        if(!initializedPositions.contains(key)) {
            rebuildOpenPositions(brokerAccount, instrumentId);
        }

    }

    public Queue<OpenPosition> copyQueue(Queue<OpenPosition> source) {

        Queue<OpenPosition> copy = new LinkedList<>();

        for(OpenPosition position : source) {
            OpenPosition copiedPosition = new OpenPosition(
                    position.getExecution()
            );

            BigDecimal alreadyClosed = position.getExecution()
                    .getQuantity()
                    .subtract(position.getRemainingQuantity());

            if(alreadyClosed.compareTo(BigDecimal.ZERO) > 0) {
                copiedPosition.reduceQuantity(alreadyClosed);
            }

            copy.add(copiedPosition);
        }

        return copy;
    }

    public void invalidatePositionsOnRollback(PositionKey key) {

        if(!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if(status != STATUS_COMMITTED) {
                            openPositions.remove(key);
                            initializedPositions.remove(key);
                        }
                    }
                }
        );

    }

    private record ReconstructedTrade(
            Execution closingExecution,
            BigDecimal quantity,
            BigDecimal entryPrice,
            BigDecimal exitPrice,
            LocalDateTime entryTime,
            LocalDateTime exitTime,
            BigDecimal profitLoss
    ) {}


}
