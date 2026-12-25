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

package com.skalicky.cryptobot.businesslogic.impl.datetime;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

public class FixableLocalDateTimeProviderImpl implements FixableLocalDateTimeProvider {

    @Nullable
    private LocalDateTime fixedDateTime;

    @Override
    @NotNull
    public LocalDateTime now() {
        return fixedDateTime == null ? LocalDateTime.now(ZoneOffset.UTC) : fixedDateTime;
    }

    @Override
    @NotNull
    public LocalDateTime fix() {
        fixedDateTime = LocalDateTime.now(ZoneOffset.UTC);
        return fixedDateTime;
    }

    @Override
    public void fix(@NotNull final LocalDateTime dateTime) {
        fixedDateTime = dateTime;
    }
}
