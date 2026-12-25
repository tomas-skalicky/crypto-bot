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
import com.skalicky.cryptobot.businesslogic.api.model.VolumeMultiplierBo;
import com.skalicky.cryptobot.businesslogic.impl.datetime.FixableLocalDateTimeProvider;
import com.skalicky.cryptobot.businesslogic.impl.datetime.FixableLocalDateTimeProviderImpl;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.ClosedOrderBo;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.ClosedOrderBoBuilder;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.OpenOrderBo;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.OpenOrderBoBuilder;
import com.skalicky.cryptobot.exchange.tradingplatform.connectorfacade.api.bo.enums.OrderTypeBoEnum;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.BDDAssertions.catchThrowable;
import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.reset;
import static org.mockito.BDDMockito.verify;
import static org.mockito.BDDMockito.verifyNoMoreInteractions;
import static org.mockito.BDDMockito.willDoNothing;

public class CryptoBotOrchestratingLogicImplUTest {

    @NotNull
    private final CryptoBotLogic cryptoBotLogic = mock(CryptoBotLogic.class);
    @NotNull
    private final FixableLocalDateTimeProvider fixableLocalDateTimeProvider = new FixableLocalDateTimeProviderImpl();
    @NotNull
    private final CryptoBotOrchestratingLogicImpl cryptoBotOrchestratingLogicImpl = new CryptoBotOrchestratingLogicImpl(
            cryptoBotLogic, fixableLocalDateTimeProvider);

    @AfterEach
    public void assertAndCleanMocks() {
        verifyNoMoreInteractions(cryptoBotLogic);
        reset(cryptoBotLogic);
    }

    @Test
    public void test_orchestrateExecution_when_retrieveClosedOrdersWithTradesThrowsException_then_exceptionIsNotCaught() {
        // Given
        fixableLocalDateTimeProvider.fix();

        final String tradingPlatformName = "bittrex";
        final LocalDateTime expectedFrom = fixableLocalDateTimeProvider.now().minusDays(3);
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willThrow(
                IllegalArgumentException.class);
        final BigDecimal volumeInBaseCurrencyToInvestPerRun = new BigDecimal("155");
        final String baseCurrencyLabel = "USDT";
        final String quoteCurrencyLabel = "MNR";
        final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal = new BigDecimal("0.025");
        final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours = 36;

        final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice = ImmutableList.of(
                new VolumeMultiplierBo(null, BigDecimal.ONE));

        // When
        final Throwable caughtThrowable = catchThrowable(() -> cryptoBotOrchestratingLogicImpl.orchestrateExecution(
                tradingPlatformName, volumeInBaseCurrencyToInvestPerRun, volumeMultiplierOrderedAscByPrice,
                baseCurrencyLabel, quoteCurrencyLabel, offsetRatioOfLimitPriceToBidPriceInDecimal,
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours));

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);

        then(caughtThrowable).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void test_orchestrateExecution_when_minOffsetFromOpenDateTimeOfClosedOrdersNotSatisfied_then_noReportingAndNoOrderPlaced() {
        // Given
        final LocalDateTime now = fixableLocalDateTimeProvider.fix();
        final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours = 25;

        final String tradingPlatformName = "bittrex";
        final ImmutableList<ClosedOrderBo> closedOrdersWithTrades = ImmutableList.of(
                ClosedOrderBoBuilder.aClosedOrderBo() //
                        .withOpenDateTime(
                                now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours).plusNanos(1)).build(),
                ClosedOrderBoBuilder.aClosedOrderBo() //
                        .withOpenDateTime(now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours)).build());
        final LocalDateTime expectedFrom = fixableLocalDateTimeProvider.now().minusDays(3);
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willReturn(
                closedOrdersWithTrades);

        willDoNothing().given(cryptoBotLogic).reportClosedOrders(closedOrdersWithTrades, expectedFrom,
                tradingPlatformName);

        final ImmutableList<OpenOrderBo> openOrders = ImmutableList.of();
        given(cryptoBotLogic.retrieveOpenOrders(tradingPlatformName)).willReturn(openOrders);

        willDoNothing().given(cryptoBotLogic).reportOpenOrders(openOrders, tradingPlatformName);

        final BigDecimal volumeInBaseCurrencyToInvestPerRun = new BigDecimal("155");
        final String baseCurrencyLabel = "USDT";
        final String quoteCurrencyLabel = "MNR";
        final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal = new BigDecimal("0.025");

        final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice = ImmutableList.of(
                new VolumeMultiplierBo(null, BigDecimal.ONE));

        // When
        cryptoBotOrchestratingLogicImpl.orchestrateExecution(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, baseCurrencyLabel, quoteCurrencyLabel,
                offsetRatioOfLimitPriceToBidPriceInDecimal,
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours);

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).retrieveOpenOrders(tradingPlatformName);
    }

    @Test
    public void test_orchestrateExecution_when_minOffsetFromOpenDateTimeOfOpenOrdersNotSatisfied_then_noReportingAndNoOrderPlaced() {
        // Given
        final LocalDateTime now = fixableLocalDateTimeProvider.fix();
        final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours = 25;

        final String tradingPlatformName = "bittrex";
        final ImmutableList<ClosedOrderBo> closedOrdersWithTrades = ImmutableList.of();
        final LocalDateTime expectedFrom = fixableLocalDateTimeProvider.now().minusDays(3);
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willReturn(
                closedOrdersWithTrades);

        willDoNothing().given(cryptoBotLogic).reportClosedOrders(closedOrdersWithTrades, expectedFrom,
                tradingPlatformName);

        final ImmutableList<OpenOrderBo> openOrders = ImmutableList.of(
                OpenOrderBoBuilder.aOpenOrderBo() //
                        .withOpenDateTime(now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours)).build(),
                OpenOrderBoBuilder.aOpenOrderBo() //
                        .withOpenDateTime(
                                now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours).plusNanos(1)).build());
        given(cryptoBotLogic.retrieveOpenOrders(tradingPlatformName)).willReturn(openOrders);

        willDoNothing().given(cryptoBotLogic).reportOpenOrders(openOrders, tradingPlatformName);

        final BigDecimal volumeInBaseCurrencyToInvestPerRun = new BigDecimal("155");
        final String baseCurrencyLabel = "USDT";
        final String quoteCurrencyLabel = "MNR";
        final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal = new BigDecimal("0.025");

        final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice = ImmutableList.of(
                new VolumeMultiplierBo(null, BigDecimal.ONE));

        // When
        cryptoBotOrchestratingLogicImpl.orchestrateExecution(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, baseCurrencyLabel, quoteCurrencyLabel,
                offsetRatioOfLimitPriceToBidPriceInDecimal,
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours);

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).retrieveOpenOrders(tradingPlatformName);
    }

    @Test
    public void test_orchestrateExecution_when_minOffsetFromOpenDateTimeSatisfied_then_orderPlaced() {
        // Given
        final LocalDateTime now = fixableLocalDateTimeProvider.fix();
        final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours = 36;

        final String tradingPlatformName = "bittrex";
        final ImmutableList<ClosedOrderBo> closedOrdersWithTrades = ImmutableList.of(
                ClosedOrderBoBuilder.aClosedOrderBo() //
                        .withOpenDateTime(
                                now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours).minusHours(2)).build());
        final LocalDateTime expectedFrom = fixableLocalDateTimeProvider.now().minusDays(3);
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willReturn(
                closedOrdersWithTrades);

        willDoNothing().given(cryptoBotLogic).reportClosedOrders(closedOrdersWithTrades, expectedFrom,
                tradingPlatformName);

        final ImmutableList<OpenOrderBo> openOrders = ImmutableList.of(
                OpenOrderBoBuilder.aOpenOrderBo() //
                        .withOpenDateTime(now.minusHours(minOffsetFromOpenDateTimeOfLastBuyOrderInHours)).build());
        given(cryptoBotLogic.retrieveOpenOrders(tradingPlatformName)).willReturn(openOrders);

        willDoNothing().given(cryptoBotLogic).reportOpenOrders(openOrders, tradingPlatformName);

        final BigDecimal volumeInBaseCurrencyToInvestPerRun = new BigDecimal("155");
        final String baseCurrencyLabel = "USDT";
        final String quoteCurrencyLabel = "MNR";
        final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal = new BigDecimal("0.025");

        final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice = ImmutableList.of(
                new VolumeMultiplierBo(null, BigDecimal.ONE));

        // When
        cryptoBotOrchestratingLogicImpl.orchestrateExecution(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, baseCurrencyLabel, quoteCurrencyLabel,
                offsetRatioOfLimitPriceToBidPriceInDecimal,
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours);

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).reportClosedOrders(closedOrdersWithTrades, expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).retrieveOpenOrders(tradingPlatformName);
        verify(cryptoBotLogic).reportOpenOrders(openOrders, tradingPlatformName);
        verify(cryptoBotLogic).placeBuyOrderIfEnoughAvailable(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, baseCurrencyLabel, quoteCurrencyLabel,
                offsetRatioOfLimitPriceToBidPriceInDecimal);
    }

    @Test
    public void test_orchestrateExecution_when_minOffsetLongerThan3Days_and_lastBuyOrderOlderThan3Days_then_orderIsFound_and_noOrderPlaced() {
        // Given
        final LocalDateTime now = fixableLocalDateTimeProvider.fix();
        final int oneWeekInHours = 7 * 24;

        final String tradingPlatformName = "bittrex";
        final LocalDateTime expectedFrom = now.minusHours(oneWeekInHours + 24);
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willReturn(
                ImmutableList.of(ClosedOrderBoBuilder.aClosedOrderBo() //
                        .withOpenDateTime(now.minusHours(73)).build()));
        given(cryptoBotLogic.retrieveOpenOrders(tradingPlatformName)).willReturn(ImmutableList.of());

        // When
        cryptoBotOrchestratingLogicImpl.orchestrateExecution(tradingPlatformName, new BigDecimal("155"),
                ImmutableList.of(new VolumeMultiplierBo(null, BigDecimal.ONE)), "USDT", "MNR",
                new BigDecimal("0.025"), oneWeekInHours);

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).retrieveOpenOrders(tradingPlatformName);
    }

    @Test
    public void test_orchestrateExecution_when_onlySellOrdersWithinMinOffset_then_orderPlaced() {
        // Given
        final LocalDateTime now = fixableLocalDateTimeProvider.fix();
        final int minOffsetFromOpenDateTimeOfLastBuyOrderInHours = 36;

        final String tradingPlatformName = "bittrex";
        final LocalDateTime expectedFrom = now.minusDays(3);
        final ImmutableList<ClosedOrderBo> closedOrdersWithTrades = ImmutableList.of(
                ClosedOrderBoBuilder.aClosedOrderBo() //
                        .withOrderType(OrderTypeBoEnum.SELL) //
                        .withOpenDateTime(now.minusHours(2)).build());
        given(cryptoBotLogic.retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName)).willReturn(
                closedOrdersWithTrades);
        final ImmutableList<OpenOrderBo> openOrders = ImmutableList.of(
                OpenOrderBoBuilder.aOpenOrderBo() //
                        .withOrderType(OrderTypeBoEnum.SELL) //
                        .withOpenDateTime(now.minusHours(1)).build());
        given(cryptoBotLogic.retrieveOpenOrders(tradingPlatformName)).willReturn(openOrders);

        final BigDecimal volumeInBaseCurrencyToInvestPerRun = new BigDecimal("155");
        final BigDecimal offsetRatioOfLimitPriceToBidPriceInDecimal = new BigDecimal("0.025");
        final ImmutableList<VolumeMultiplierBo> volumeMultiplierOrderedAscByPrice = ImmutableList.of(
                new VolumeMultiplierBo(null, BigDecimal.ONE));

        // When
        cryptoBotOrchestratingLogicImpl.orchestrateExecution(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, "USDT", "MNR", offsetRatioOfLimitPriceToBidPriceInDecimal,
                minOffsetFromOpenDateTimeOfLastBuyOrderInHours);

        // Then
        verify(cryptoBotLogic).retrieveClosedOrdersWithTrades(expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).retrieveOpenOrders(tradingPlatformName);
        verify(cryptoBotLogic).reportClosedOrders(closedOrdersWithTrades, expectedFrom, tradingPlatformName);
        verify(cryptoBotLogic).reportOpenOrders(openOrders, tradingPlatformName);
        verify(cryptoBotLogic).placeBuyOrderIfEnoughAvailable(tradingPlatformName, volumeInBaseCurrencyToInvestPerRun,
                volumeMultiplierOrderedAscByPrice, "USDT", "MNR", offsetRatioOfLimitPriceToBidPriceInDecimal);
    }
}
