package com.company.crm.common.storage;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** FR-1.5: documents in a bucket, against a small stand-in for an S3-compatible service. */
class S3DocumentStorageTest {

    @TempDir Path folder;

    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private volatile String encryptionHeader;
    private volatile String authorization;
    private volatile boolean broken;
    private HttpServer server;
    private LocalDocumentStorage local;
    private S3DocumentStorage storage;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] request = exchange.getRequestBody().readAllBytes();
            byte[] response = new byte[0];
            int status = 200;
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            if (broken) {
                status = 403;
                response = "<Error><Code>AccessDenied</Code><Message>no</Message></Error>".getBytes();
            } else if (exchange.getRequestMethod().equals("PUT")) {
                encryptionHeader = exchange.getRequestHeaders().getFirst("x-amz-server-side-encryption");
                objects.put(path, request);
            } else if (exchange.getRequestMethod().equals("DELETE")) {
                objects.remove(path);
                status = 204;
            } else if (objects.containsKey(path)) {
                response = objects.get(path);
            } else {
                status = 404;
                response = "<Error><Code>NoSuchKey</Code><Message>missing</Message></Error>".getBytes();
            }
            exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);
            if (response.length > 0) {
                exchange.getResponseBody().write(response);
            }
            exchange.close();
        });
        server.start();
        local = new LocalDocumentStorage(folder.toString());
        storage = storage("AES256");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void storesReadsAndDeletesInTheBucket() throws IOException {
        storage.store("7/customer/3/abc", content("contract"));
        assertThat(objects).containsOnlyKeys("/crm-files/7/customer/3/abc");
        assertThat(objects.get("/crm-files/7/customer/3/abc")).isEqualTo("contract".getBytes());
        assertThat(encryptionHeader).isEqualTo("AES256");
        assertThat(authorization).startsWith("AWS4-HMAC-SHA256 Credential=test-id/");
        assertThat(folder).isEmptyDirectory();
        assertThat(read("7/customer/3/abc")).isEqualTo("contract");

        storage.delete("7/customer/3/abc");
        assertThat(objects).isEmpty();
        assertThatThrownBy(() -> storage.open("7/customer/3/abc")).isInstanceOf(NoSuchFileException.class);
        assertThat(storage.provider()).isEqualTo("s3");
    }

    @Test
    void filesStoredOnDiskBeforeTheSwitchStayAvailable() throws IOException {
        local.store("7/old", content("old file"));
        assertThat(read("7/old")).isEqualTo("old file");
        storage.delete("7/old");
        assertThatThrownBy(() -> local.open("7/old")).isInstanceOf(NoSuchFileException.class);
    }

    @Test
    void encryptionCanBeSwitchedOffForServicesWithoutIt() throws IOException {
        storage("none").store("a", content("x"));
        assertThat(encryptionHeader).isNull();
    }

    @Test
    void aRefusalIsReportedAsAnIoException() {
        broken = true;
        assertThatThrownBy(() -> storage.store("a", content("x"))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> storage.open("a")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> storage.delete("a")).isInstanceOf(IOException.class);
    }

    @Test
    void theBucketSettingDecidesWhichStorageIsUsed() {
        ApplicationContextRunner context = new ApplicationContextRunner()
                .withUserConfiguration(LocalDocumentStorage.class, S3DocumentStorage.class)
                .withPropertyValues("app.documents.storage-path=" + folder.toString().replace('\\', '/'), "app.documents.s3.region=eu-west-1",
                        "app.documents.s3.endpoint=", "app.documents.s3.access-key=id", "app.documents.s3.secret-key=key",
                        "app.documents.s3.encryption=AES256");
        context.withPropertyValues("app.documents.s3.bucket=").run(c -> assertThat(c.getBean(DocumentStorage.class)).isInstanceOf(LocalDocumentStorage.class));
        context.withPropertyValues("app.documents.s3.bucket=crm-files").run(c -> assertThat(c.getBean(DocumentStorage.class)).isInstanceOf(S3DocumentStorage.class));
    }

    private S3DocumentStorage storage(String encryption) {
        return new S3DocumentStorage("crm-files", "us-east-1", "http://127.0.0.1:" + server.getAddress().getPort(),
                "test-id", "test-key", encryption, local);
    }

    private String read(String key) throws IOException {
        try (var in = storage.open(key)) {
            return new String(in.readAllBytes());
        }
    }

    private static ByteArrayInputStream content(String text) {
        return new ByteArrayInputStream(text.getBytes());
    }
}
