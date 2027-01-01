package com.aarudh.export_management.windows.client;

import com.aarudh.export_management.dto.Access.*;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class SessionClient {
    private static final String ROOT = PurchaseOrderApiClient.BASE_URL + "/windows/";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicReference<SessionClient> ACTIVE = new AtomicReference<>();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .connectTimeout(Duration.ofSeconds(10)).build();
    private final Consumer<String> signedOut;
    private Session user;

    private SessionClient(Consumer<String> signedOut) {
        this.signedOut = signedOut;
    }

    public static SessionClient current() {
        var session = ACTIVE.get();
        if (session == null) throw new IllegalStateException("Sign in to continue.");
        return session;
    }

    public static boolean signedIn() {
        return ACTIVE.get() != null;
    }

    public String username() {
        return user.username();
    }

    public boolean can(Permission permission) {
        return user.permissions().contains(permission);
    }

    private static HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(ROOT + path)).timeout(Duration.ofSeconds(15));
    }

    public static void login(String username, String password, Consumer<String> signedOut)
            throws IOException, InterruptedException {
        var session = new SessionClient(signedOut);
        try {
            String csrf = session.exchange(request("auth/csrf").GET().build(), 200);
            String form = "username=" + URLEncoder.encode(username.strip(), StandardCharsets.UTF_8)
                    + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
            session.exchange(request("auth/login").header("Content-Type", "application/x-www-form-urlencoded")
                    .header("X-CSRF-TOKEN", csrf).POST(HttpRequest.BodyPublishers.ofString(form)).build(), 204);
            String body = session.exchange(request("auth/session").GET().build(), 200);
            session.user = JSON.readValue(body, Session.class);
            if (!ACTIVE.compareAndSet(null, session)) throw new IOException("Already signed in.");
        } finally {
            if (ACTIVE.get() != session) session.client.shutdownNow();
        }
    }

    private String exchange(HttpRequest request, int expected) throws IOException, InterruptedException {
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401) throw new IOException("Invalid username or password, or account disabled.");
        if (response.statusCode() != expected) throw new IOException("Authentication request failed: HTTP " + response.statusCode());
        return response.body();
    }

    public void logout() {
        String message = "";
        try {
            exchange(request("auth/logout").header("X-CSRF-TOKEN", user.csrfToken())
                    .POST(HttpRequest.BodyPublishers.noBody()).build(), 204);
        } catch (IOException ex) {
            message = "Signed out locally. Server logout could not be confirmed.";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            message = "Signed out locally. Server logout was interrupted.";
        } finally {
            end(message);
        }
    }

    private void end(String message) {
        if (ACTIVE.compareAndSet(this, null)) {
            client.shutdownNow();
            signedOut.accept(message);
        }
    }

    <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        if (ACTIVE.get() != this) throw new IOException("Sign in to continue.");
        if (!request.method().equals("GET")) {
            request = HttpRequest.newBuilder(request, (name, value) -> true)
                    .setHeader("X-CSRF-TOKEN", user.csrfToken()).build();
        }
        var response = client.send(request, handler);
        // An expired session on a write can fail the CSRF check before authentication runs.
        if (response.statusCode() == 401 || (response.statusCode() == 403
                && client.send(request("auth/session").GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode() == 401)) {
            end("Your session expired or your access changed. Please sign in again.");
            throw new IOException("Session expired.");
        }
        if (response.statusCode() == 403) {
            throw new IOException("Access denied. Check your permissions or sign in again.");
        }
        return response;
    }

    public Directory directory() throws IOException, InterruptedException {
        var response = send(request("admin/access").GET().build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Could not load users and roles: HTTP " + response.statusCode());
        return JSON.readValue(response.body(), Directory.class);
    }

    public void saveUser(SaveAccount account) throws IOException, InterruptedException {
        save("admin/users", account);
    }

    public void saveRole(SaveRole role) throws IOException, InterruptedException {
        save("admin/roles", role);
    }

    private void save(String path, Object input) throws IOException, InterruptedException {
        var request = request(path).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(input))).build();
        var response = send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 204) {
            throw new IOException(switch (response.statusCode()) {
                case 400, 409 -> response.body();
                default -> "Access update failed: HTTP " + response.statusCode();
            });
        }
    }
}
