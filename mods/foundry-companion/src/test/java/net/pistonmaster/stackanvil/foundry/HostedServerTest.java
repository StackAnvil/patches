package net.pistonmaster.stackanvil.foundry;

import static net.pistonmaster.stackanvil.foundry.FoundryCliTest.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class HostedServerTest {

    private static final FoundryServer SERVER = new FoundryServer(
            UUID.fromString("2b5f0d8e-8f3c-4a43-9c55-0c9f4a1f2d11"), "Friends", 19140, "1.26.60.6", List.of());

    @Test
    void aReadyEventDuringStopLeavesTheServerStoppingUntilExit() throws Exception {
        try (ControlledProcess process = new ControlledProcess()) {
            final HostedServer hosted = new HostedServer(SERVER, process);
            final Thread stopping = Thread.ofPlatform().daemon().start(hosted::stop);
            assertTrue(process.closingInput.await(5, TimeUnit.SECONDS));

            process.emit("""
                    {"event":"ready","host":"127.0.0.1","port":19140}
                    {"event":"log","line":"Ready event sent"}
                    """);
            await(() -> "Ready event sent".equals(hosted.lastLog()));
            assertEquals(HostedServer.State.STOPPING, hosted.state());

            process.allowInputClose.countDown();
            assertTrue(stopping.join(Duration.ofSeconds(5)));
            process.emit("{\"event\":\"stopped\"}\n");
            process.exit(0);
            await(() -> hosted.state() == HostedServer.State.STOPPED);
        }
    }

    @Test
    void anExitDuringStopPublishesFailureAndFurtherStopsReturn() throws Exception {
        try (ControlledProcess process = new ControlledProcess()) {
            final HostedServer hosted = new HostedServer(SERVER, process);
            final Thread stopping = Thread.ofPlatform().daemon().start(hosted::stop);
            assertTrue(process.closingInput.await(5, TimeUnit.SECONDS));

            process.exit(1);
            await(() -> hosted.state() == HostedServer.State.FAILED);
            assertEquals("Bedrock Foundry exited with code 1.", hosted.failure());

            final Thread lateStop = Thread.ofPlatform().daemon().start(hosted::stop);
            assertTrue(lateStop.join(Duration.ofSeconds(5)));
            process.allowInputClose.countDown();
            assertTrue(stopping.join(Duration.ofSeconds(5)));
            assertEquals(HostedServer.State.FAILED, hosted.state());
        }
    }

    @Test
    void anInterruptedEventReaderPublishesStoppedAfterFoundryExits() throws Exception {
        try (ControlledProcess process = new ControlledProcess()) {
            final HostedServer hosted = new HostedServer(SERVER, process);
            process.emit("{\"event\":\"stopped\"}\n");
            process.events.close();

            process.waitingForExit.get(5, TimeUnit.SECONDS).interrupt();
            assertTrue(process.interruptedWhileWaitingForExit.await(5, TimeUnit.SECONDS));
            assertTrue(hosted.active());

            process.exit(0);
            await(() -> hosted.state() == HostedServer.State.STOPPED);
        }
    }

    private static final class ControlledProcess extends Process implements AutoCloseable {

        private final CountDownLatch closingInput = new CountDownLatch(1);
        private final CountDownLatch allowInputClose = new CountDownLatch(1);
        private final CountDownLatch exited = new CountDownLatch(1);
        private final CompletableFuture<Thread> waitingForExit = new CompletableFuture<>();
        private final CountDownLatch interruptedWhileWaitingForExit = new CountDownLatch(1);
        private final PipedInputStream stdout = new PipedInputStream();
        private final PipedOutputStream events = new PipedOutputStream(this.stdout);
        private final OutputStream stdin = new OutputStream() {
            @Override
            public void write(final int value) {
                throw new AssertionError("Foundry shutdown should close stdin");
            }

            @Override
            public void close() throws IOException {
                closingInput.countDown();
                try {
                    allowInputClose.await();
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException(e);
                }
            }
        };
        private int exitCode;

        private ControlledProcess() throws IOException {}

        private void emit(final String lines) throws IOException {
            this.events.write(lines.getBytes(StandardCharsets.UTF_8));
            this.events.flush();
        }

        private void exit(final int code) throws IOException {
            this.exitCode = code;
            this.events.close();
            this.exited.countDown();
        }

        @Override
        public OutputStream getOutputStream() {
            return this.stdin;
        }

        @Override
        public InputStream getInputStream() {
            return this.stdout;
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            this.waitingForExit.complete(Thread.currentThread());
            try {
                this.exited.await();
            } catch (final InterruptedException e) {
                this.interruptedWhileWaitingForExit.countDown();
                throw e;
            }
            return this.exitValue();
        }

        @Override
        public int exitValue() {
            if (this.exited.getCount() != 0) {
                throw new IllegalThreadStateException("Foundry is still running");
            }
            return this.exitCode;
        }

        @Override
        public void destroy() {
            throw new AssertionError("Foundry shutdown should close stdin");
        }

        @Override
        public void close() throws IOException {
            this.allowInputClose.countDown();
            if (this.exited.getCount() != 0) {
                this.exit(1);
            }
        }
    }

}
