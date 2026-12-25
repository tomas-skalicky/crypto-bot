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


package com.skalicky.cryptobot.application;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.BDDAssertions.catchThrowable;
import static org.assertj.core.api.BDDAssertions.then;

public class CryptoBotArgumentsUTest {

    @Test
    public void test_parse_when_allArgumentsProvided_then_valuesTakenOverExactly() {
        // When
        final CryptoBotArguments arguments = parse(
                "--baseCurrency", "EUR",
                "--quoteCurrency", "BTC",
                "--volumeInBaseCurrencyToInvestPerRun", "50.10",
                "--volumeMultipliers", "18000:1.4;20000:1.1;100000:1;:0.7",
                "--tradingPlatformName", "kraken",
                "--tradingPlatformApiKey", "ab+c/d=",
                "--tradingPlatformApiSecret", "ef+g/h==",
                "--offsetRatioOfLimitPriceToBidPriceInDecimal", "0.010",
                "--minOffsetFromOpenDateTimeOfLastBuyOrderInHours", "48",
                "--slackWebhookUrl", "http://localhost/services/T0/B0?a=b,c");

        // Then
        then(arguments.getBaseCurrency()).isEqualTo("EUR");
        then(arguments.getQuoteCurrency()).isEqualTo("BTC");
        then(arguments.getVolumeInBaseCurrencyToInvestPerRun()).isEqualTo(new BigDecimal("50.10"));
        then(arguments.getVolumeMultipliers()).isEqualTo("18000:1.4;20000:1.1;100000:1;:0.7");
        then(arguments.getTradingPlatformName()).isEqualTo("kraken");
        then(arguments.getTradingPlatformKey()).isEqualTo("ab+c/d=");
        then(arguments.getTradingPlatformSecret()).isEqualTo("ef+g/h==");
        then(arguments.getOffsetRatioOfLimitPriceToBidPriceInDecimal()).isEqualTo(new BigDecimal("0.010"));
        then(arguments.getMinOffsetFromOpenDateTimeOfLastBuyOrderInHours()).isEqualTo(48);
        then(arguments.getSlackWebhookUrl()).isEqualTo("http://localhost/services/T0/B0?a=b,c");
    }

    @Test
    public void test_parse_when_onlyRequiredArgumentsProvided_then_defaultsUsed() {
        // When
        final CryptoBotArguments arguments = parse(
                "--baseCurrency", "EUR",
                "--quoteCurrency", "BTC",
                "--volumeInBaseCurrencyToInvestPerRun", "50",
                "--tradingPlatformName", "kraken",
                "--tradingPlatformApiKey", "key",
                "--tradingPlatformApiSecret", "secret",
                "--offsetRatioOfLimitPriceToBidPriceInDecimal", "0.01");

        // Then
        then(arguments.getVolumeMultipliers()).isEqualTo(":1");
        then(arguments.getMinOffsetFromOpenDateTimeOfLastBuyOrderInHours()).isEqualTo(24);
        then(arguments.getSlackWebhookUrl()).isNull();
    }

    /**
     * This way, the API secret appears neither in the crontab nor in the list of running processes.
     */
    @Test
    public void test_parse_when_argumentsInFile_then_valuesTakenOverExactly(@TempDir @NotNull final Path directory) throws IOException {
        // Given
        final Path file = Files.writeString(directory.resolve("arguments.txt"), String.join("\n",
                "--baseCurrency", "EUR",
                "--quoteCurrency", "BTC",
                "--volumeInBaseCurrencyToInvestPerRun", "50",
                "--volumeMultipliers", "18000:1.4;:0.7",
                "--tradingPlatformName", "kraken",
                "--tradingPlatformApiKey", "ab+c/d=",
                "--tradingPlatformApiSecret", "ef+g/h==",
                "--offsetRatioOfLimitPriceToBidPriceInDecimal", "0.01",
                "--minOffsetFromOpenDateTimeOfLastBuyOrderInHours", "48",
                ""));

        // When
        final CryptoBotArguments arguments = parse("@" + file);

        // Then
        then(arguments.getVolumeInBaseCurrencyToInvestPerRun()).isEqualTo(new BigDecimal("50"));
        then(arguments.getVolumeMultipliers()).isEqualTo("18000:1.4;:0.7");
        then(arguments.getTradingPlatformKey()).isEqualTo("ab+c/d=");
        then(arguments.getTradingPlatformSecret()).isEqualTo("ef+g/h==");
        then(arguments.getOffsetRatioOfLimitPriceToBidPriceInDecimal()).isEqualTo(new BigDecimal("0.01"));
        then(arguments.getMinOffsetFromOpenDateTimeOfLastBuyOrderInHours()).isEqualTo(48);
    }

    @Test
    public void test_parse_when_requiredArgumentMissing_then_exception() {
        // Given
        final var requiredArguments = List.of("--baseCurrency", "--quoteCurrency",
                "--volumeInBaseCurrencyToInvestPerRun", "--tradingPlatformName", "--tradingPlatformApiKey",
                "--tradingPlatformApiSecret", "--offsetRatioOfLimitPriceToBidPriceInDecimal");

        for (final String missingArgument : requiredArguments) {
            final String[] args = requiredArguments.stream()
                    .filter(argument -> !argument.equals(missingArgument))
                    .flatMap(argument -> Stream.of(argument, "1"))
                    .toArray(String[]::new);

            // When
            final Throwable caughtThrowable = catchThrowable(() -> parse(args));

            // Then
            then(caughtThrowable)
                    .isInstanceOf(ParameterException.class)
                    .hasMessage("The following option is required: [" + missingArgument + "]");
        }
    }

    @NotNull
    private static CryptoBotArguments parse(@NotNull final String... args) {
        final var arguments = new CryptoBotArguments();
        JCommander.newBuilder()
                .addObject(arguments)
                .build()
                .parse(args);
        return arguments;
    }
}
