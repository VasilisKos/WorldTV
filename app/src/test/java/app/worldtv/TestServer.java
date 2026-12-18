package app.worldtv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** A plain HTTP server on the loopback address for tests: each request is answered by a handler, one at a time. */
final class TestServer {
    private TestServer() {}

    static final class Request {
        final String path;
        /** By lower-case name. */
        final Map<String, String> headers;

        Request(String path, Map<String, String> headers) {
            this.path = path;
            this.headers = headers;
        }
    }

    interface Handler {
        /** The whole reply, see {@link #reply}. */
        byte[] answer(Request r) throws IOException;
    }

    /** A reply that closes the connection; {@code headers} are lines that each end in CRLF. */
    static byte[] reply(int code, String headers, String body) {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : code == 304 ? "Not Modified" : "Status") + "\r\n"
                + headers + (code == 304 ? "" : "Content-Length: " + b.length + "\r\n") + "Connection: close\r\n\r\n";
        byte[] h = head.getBytes(StandardCharsets.UTF_8);
        byte[] all = java.util.Arrays.copyOf(h, h.length + (code == 304 ? 0 : b.length));
        if (code != 304) System.arraycopy(b, 0, all, h.length, b.length);
        return all;
    }

    /** Starts answering at once; close the socket to stop. */
    static ServerSocket start(Handler handler) throws IOException {
        return start(handler, Runnable::run);
    }

    static ServerSocket start(Handler handler, java.util.concurrent.Executor executor) throws IOException {
        ServerSocket server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    executor.execute(() -> respond(socket, handler));
                } catch (IOException ignored) {
                    // server closed
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return server;
    }

    private static void respond(Socket socket, Handler handler) {
        try (Socket s = socket) {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String first = in.readLine();
            if (first == null) return;
            String[] parts = first.split(" ");
            Map<String, String> headers = new HashMap<>();
            int length = 0;
            for (String line; (line = in.readLine()) != null && !line.isEmpty(); ) {
                int colon = line.indexOf(':');
                if (colon > 0) headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT), line.substring(colon + 1).trim());
            }
            String declared = headers.get("content-length");
            if (declared != null) length = Integer.parseInt(declared);
            for (int i = 0; i < length; i++) in.read();
            OutputStream out = s.getOutputStream();
            out.write(handler.answer(new Request(parts.length > 1 ? parts[1] : "/", headers)));
            out.flush();
        } catch (IOException ignored) {
            // closed, or the caller hung up
        }
    }
}
