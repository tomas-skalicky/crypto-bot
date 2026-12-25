/*
 * A program to automatically trade cryptocurrencies.
 * Copyright (C) 2020 Tomas Skalicky
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.skalicky.cryptobot.businesslogic.impl;

import com.google.common.collect.ImmutableList;
import com.skalicky.cryptobot.businesslogic.api.CryptoBotOrchestratingLogic;
import com.skalicky.cryptobot.businesslogic.api.model.VolumeMultiplierBo;
import com.skalicky.cryptobot.businesslogic.impl.constants.CryptoBotBusinessLogicConstants;
import com.skalicky.cryptobot.businesslogic.impl.datetime.LocalDateTimeProvider;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.ClosedOrderBo;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.OpenOrderBo;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.enums.OrderTypeBoEnum;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

public class CryptoBotOrchestratingLogicImpl implements CryptoBotOrchestratingLogic {

    @NotNull
    private static final Logger logger = LoggerFactory.getLogger(CryptoBotOrchestratingLogicImpl.class);
    private static final int MIN_CLOSED_ORDERS_PERIOD_IN_HOURS = 72;
    /**
     * Covers time shifts, e.g. caused by the daylight saving time.
     */
    private static final int CLOSED_ORDERS_PERIOD_RESERVE_IN_HOURS = 24;

    @NotNull
    private final CryptoBotLogic cryptoBotLogic;
    @NotNull
    private final LocalDateTimeProvider localDateTimeProvider;

    public CryptoBotOrchestratingLogicImpl(@NotNull final CryptoBotLogic cryptoBotLogic,
                                           @NotNull final LocalDateTimeProvider localDateTimeProvider) {
        this.cryptoBotLogic = cryptoBotLogic;
        this.localDateTimeProvider = localDateTimeProvider;
    }

    @Override
    public void orchestrateExecution(@NotNull final String tradingPlatformName,
                                     @NotNull final BigDecimal volumeInBaseCurrencyToInvestPerRun,
                                     @NotNull final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice,
                                     @NotNull final String baseCurrencyLabel,
                                     @NotNull final String quoteCurrencyLabel,
                                     @NotNull final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal,
                                     final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours) {

        // The period must be longer than the required offset. Otherwise, the last BUY order would not be found and
        // the bot would buy too early.
        final LocalDateTime from = localDateTimeProvider.now().minusHours(Math.max(MIN_CLOSED_ORDERS_PERIOD_IN_HOURS,
                (long) minOffsetFromOpenDateTimeOfLastBuyOrderInHours + CLOSED_ORDERS_PERIOD_RESERVE_IN_HOURS));
        final ImmutableList<ClosedOrderBo> closedOrdersWithTrades = cryptoBotLogic.retrieveClosedOrdersWithTrades(from,
                tradingPlatformName);

        final ImmutableList<OpenOrderBo> openOrders = cryptoBotLogic.retrieveOpenOrders(tradingPlatformName);

        final LocalDateTime buyOrderLatestOpenDateTime = extractBuyOrderLatestOpenDateTime(closedOrdersWithTrades,
                openOrders);
        final boolean minOffsetSatisfied = buyOrderLatestOpenDateTime.plusHours(
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours).compareTo(localDateTimeProvider.now()) <= 0;
        if (minOffsetSatisfied) {
            // The offset is applied to the reporting as well to reduce disturbance.
            cryptoBotLogic.reportClosedOrders(closedOrdersWithTrades, from, tradingPlatformName);
            cryptoBotLogic.reportOpenOrders(openOrders, tradingPlatformName);

            cryptoBotLogic.placeBuyOrderIfEnoughAvailable(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                    volumeMultiplierOrderedAscByPrice, baseCurrencyLabel, quoteCurrencyLabel,
                    offsetRatioOfLimitPriceToBidPriceInDecimal);
        } else {
            logger.info(
                    "A minimal required offset [{} hours] from open date-time of the last BUY order [{}] is not satisfied.",
                    minOffsetFromOpenDateTimeOfLastBuyOrderInHours,
                    buyOrderLatestOpenDateTime.format(CryptoBotBusinessLogicConstants.NOTIFICATION_DATE_TIME_FORMATTER));
        }
    }

    @NotNull
    private LocalDateTime extractBuyOrderLatestOpenDateTime(final ImmutableList<ClosedOrderBo> closedOrdersWithTrades,
                                                            final ImmutableList<OpenOrderBo> openOrders) {
        final Optional<LocalDateTime> closedOrderLatestOpenDateTime = closedOrdersWithTrades.stream() //
                .filter(order -> order.getOrderType() == OrderTypeBoEnum.BUY) //
                .map(ClosedOrderBo::getOpenDateTime) //
                .max(Comparator.naturalOrder());
        final Optional<LocalDateTime> openOrderLatestOpenDateTime = openOrders.stream() //
                .filter(order -> order.getOrderType() == OrderTypeBoEnum.BUY) //
                .map(OpenOrderBo::getOpenDateTime) //
                .max(Comparator.naturalOrder());
        return Stream.of(closedOrderLatestOpenDateTime,
                openOrderLatestOpenDateTime) //
                .filter(Optional::isPresent) //
                .flatMap(dateTime -> Stream.of(dateTime.get())) //
                .max(Comparator.naturalOrder()) //
                .orElse(LocalDateTime.MIN);
    }
}
