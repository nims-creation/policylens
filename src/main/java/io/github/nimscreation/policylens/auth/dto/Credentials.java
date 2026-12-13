package io.github.nimscreation.policylens.auth.dto;

public record Credentials(String username, String password) {
    @Override public String toString() { return "Credentials[redacted]"; }
}
