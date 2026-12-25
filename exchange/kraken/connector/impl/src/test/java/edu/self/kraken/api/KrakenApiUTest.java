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


package edu.self.kraken.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.BDDAssertions.then;

/**
 * Pins what is sent to Kraken. No request leaves the JVM: all "https" connections are replaced with
 * {@link RecordingHttpsURLConnection}.
 */
public class KrakenApiUTest {

    /**
     * Example secret and signature published on https://docs.kraken.com/api/docs/guides/spot-rest-auth/
     */
    @NotNull
    private static final String SECRET =
            "kQH5HW/8p1uGOVjbgWA7FunAmGO8lsSUXNsu3eow76sz84Q18fWxnyRzBHCd3pd5nE9qa99HAZtuZuj6F1huXg==";

    @Nullable
    private static RecordingHttpsURLConnection connection;

    @BeforeAll
    public static void replaceHttpsConnections() {
        // Can be called only once per JVM.
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new RecordingHandler() : null);
    }

    @BeforeEach
    public void setup() {
        connection = null;
    }

    @Test
    public void test_signature_when_exampleFromKrakenDocumentation_then_documentedSignature() throws Exception {
        // Given
        final var nonce = "1616492376594";
        final var postData = "nonce=1616492376594&ordertype=limit&pair=XBTUSD&price=37500&type=buy&volume=1.25";
        final byte[] path = KrakenUtils.stringToBytes(new ApiRequest().setMethod(KrakenApi.Method.ADD_ORDER));

        // When
        final String signature = KrakenUtils.base64Encode(KrakenUtils.hmacSha512(KrakenUtils.base64Decode(SECRET),
                KrakenUtils.concatArrays(path, KrakenUtils.sha256(nonce + postData))));

        // Then
        then(signature).isEqualTo(
                "4/dpxb3iT4tp/ZCVEwSnEsLxx0bqyhLpdfOpc6fn7OR8+UClSV5n9E6aSS8MPtnRfp32bAb0nmbRn6H8ndwLUQ==");
    }

    @Test
    public void test_queryPrivate_when_addOrder_then_signedPostRequestSent() throws Exception {
        // Given
        final var krakenApi = new KrakenApi();
        krakenApi.setKey("test-key");
        krakenApi.setSecret(SECRET);

        // When
        final String response = krakenApi.queryPrivate(KrakenApi.Method.ADD_ORDER, Map.of(
                "price", "7000.4",
                "oflags", "fciq,post",
                "expiretm", "+129600"));

        // Then
        then(response).isEqualTo("{\"error\":[]}");
        // Asserts to avoid warnings caused by presence of @Nullable.
        then(connection).isNotNull();
        then(connection.getURL().toString()).isEqualTo("https://api.kraken.com/0/private/AddOrder");
        then(connection.getRequestMethod()).isEqualTo("POST");
        then(connection.getRequestProperty("API-Key")).isEqualTo("test-key");

        final String postData = connection.output.toString(StandardCharsets.UTF_8);
        final String nonce = Arrays.stream(postData.split("&"))
                .filter(parameter -> parameter.startsWith("nonce="))
                .map(parameter -> parameter.substring("nonce=".length()))
                .findFirst()
                .orElseThrow();
        then(nonce).matches("\\d{13}000");
        then(postData).endsWith("&");
        then(postData.split("&")).containsExactlyInAnyOrder(
                "price=7000.4", "oflags=fciq%2Cpost", "expiretm=%2B129600", "nonce=" + nonce);
        then(connection.getRequestProperty("API-Sign")).isEqualTo(
                calculateSignature("/0/private/AddOrder", nonce, postData));
    }

    @Test
    public void test_queryPublic_when_ticker_then_unsignedPostRequestSent() throws Exception {
        // When
        final String response = new KrakenApi().queryPublic(KrakenApi.Method.TICKER, Map.of("pair", "XBTEUR"));

        // Then
        then(response).isEqualTo("{\"error\":[]}");
        // Asserts to avoid warnings caused by presence of @Nullable.
        then(connection).isNotNull();
        then(connection.getURL().toString()).isEqualTo("https://api.kraken.com/0/public/Ticker");
        then(connection.getRequestMethod()).isEqualTo("POST");
        then(connection.getRequestProperty("API-Key")).isNull();
        then(connection.getRequestProperty("API-Sign")).isNull();
        then(connection.output.toString(StandardCharsets.UTF_8)).isEqualTo("pair=XBTEUR&");
    }

    /**
     * Deliberately independent of {@link KrakenUtils}.
     */
    @NotNull
    private static String calculateSignature(@NotNull final String path,
                                             @NotNull final String nonce,
                                             @NotNull final String postData) throws Exception {
        final Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(Base64.getDecoder().decode(SECRET), "HmacSHA512"));
        mac.update(path.getBytes(StandardCharsets.UTF_8));
        mac.update(MessageDigest.getInstance("SHA-256").digest((nonce + postData).getBytes(StandardCharsets.UTF_8)));
        return Base64.getEncoder().encodeToString(mac.doFinal());
    }

    private static final class RecordingHandler extends URLStreamHandler {
        @NotNull
        @Override
        protected URLConnection openConnection(@NotNull final URL url) {
            connection = new RecordingHttpsURLConnection(url);
            return connection;
        }

        @NotNull
        @Override
        protected URLConnection openConnection(@NotNull final URL url, @Nullable final Proxy proxy) {
            return openConnection(url);
        }
    }

    private static final class RecordingHttpsURLConnection extends HttpsURLConnection {
        @NotNull
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();

        private RecordingHttpsURLConnection(@NotNull final URL url) {
            super(url);
        }

        @NotNull
        @Override
        public OutputStream getOutputStream() {
            return output;
        }

        @NotNull
        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream("{\"error\":[]}".getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public void connect() {
            throw new UnsupportedOperationException("Tests must not open a real connection");
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }

        @NotNull
        @Override
        public String getCipherSuite() {
            return "none";
        }

        @Nullable
        @Override
        public Certificate[] getLocalCertificates() {
            return null;
        }

        @NotNull
        @Override
        public Certificate[] getServerCertificates() {
            return new Certificate[0];
        }
    }
}
