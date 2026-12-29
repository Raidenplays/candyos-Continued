package io.github.raidenplays.openrcs;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RCS auto-configuration against the carrier/Google config server (the NAF), matching the
 * request shape used by the open-source rust-rcs-client, with SIM authentication via GBA.
 */
public final class Provisioning {
    private static final Pattern VERSION = Pattern.compile(
            "name=\"version\"\\s+value=\"(-?\\d+)\"", Pattern.CASE_INSENSITIVE);

    public static final class Result {
        public final int httpCode;
        public final Integer configVersion;
        public final boolean provisioned;
        public final String note;
        public String stage = "";
        Result(int c, Integer v, boolean p, String n) {
            httpCode = c; configVersion = v; provisioned = p; note = n;
        }
    }

    /** Which step failed, with a plain explanation (no identifiers). */
    public static final class StageException extends IOException {
        public final String stage;
        public final String explanation;
        StageException(String stage, String explanation, Throwable cause) {
            super(stage, cause);
            this.stage = stage;
            this.explanation = explanation;
        }
    }

    // Signs that the server wants app/device attestation rather than (or after) SIM sign-in.
    private static final Pattern ATTESTATION = Pattern.compile(
            "attest|integrity|safetynet|client[_ -]?auth|app[_ -]?verif",
            Pattern.CASE_INSENSITIVE);

    public static String query(String imsi, String imei, String msisdn, int versStored) {
        return "?vers=" + versStored + "&IMSI=" + imsi + "&IMEI=" + imei
                + "&msisdn=" + (msisdn == null ? "" : msisdn)
                + "&token=&Channel_ID=&rcs_version=11.0&rcs_profile=UP_2.4"
                + "&provisioning_version=5.0&app=ap2001&app=ap2002"
                + "&app=urn%3Aoma%3Amo%3Aext-3gpp-ims%3A1.0";
    }

    /**
     * Runs the full flow. On a 401 from the config server it bootstraps GBA against the BSF and
     * retries with a Digest built from Ks_NAF. Returns the config version the server gave.
     */
    public static Result provision(String nafHost, String bsfHost, String query, String impi,
            SimAuthenticator sim, GbaClient.Opener opener) throws IOException {
        String base = "https://" + nafHost;
        HttpURLConnection c;
        int code;
        try {
            c = open(base + "/" + query, null, opener);
            code = c.getResponseCode();
        } catch (IOException e) {
            throw new StageException("1. Google's RCS config server",
                    "Couldn't reach the config server at all (network or TLS problem).", e);
        }
        boolean authenticated = false;

        if (code == 401) {
            String realm = HttpDigest.parseChallenge(c.getHeaderField("WWW-Authenticate")).get("realm");
            c.disconnect();
            GbaClient.Bootstrap b;
            try {
                b = new GbaClient(sim).bootstrap("https://" + bsfHost, impi, nafHost, opener);
            } catch (SecurityException e) {
                throw e;
            } catch (IOException e) {
                throw new StageException("2. the carrier's SIM sign-in server (BSF)",
                        "The config server asked for SIM sign-in, but the carrier's sign-in "
                        + "server didn't complete it. Over Wi-Fi this usually means it only "
                        + "answers inside the carrier's own network.", e);
            }
            Map<String, String> ch = HttpDigest.parseChallenge(
                    open(base + "/" + query, null, opener).getHeaderField("WWW-Authenticate"));
            String uri = "/" + query;
            String auth = HttpDigest.authorization(b.btid,
                    Base64.getEncoder().encodeToString(b.ksNaf),
                    ch.getOrDefault("realm", realm == null ? nafHost : realm),
                    ch.get("nonce"), "GET", uri, randomHex(), "00000001",
                    ch.get("qop"), ch.get("opaque"), ch.get("algorithm"));
            c = open(base + "/" + query, auth, opener);
            code = c.getResponseCode();
            authenticated = true;
        }

        final String challenge = String.valueOf(c.getHeaderField("WWW-Authenticate"));
        String body = Util.read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        Integer version = null;
        Matcher m = VERSION.matcher(body);
        if (m.find()) { try { version = Integer.valueOf(m.group(1)); } catch (NumberFormatException ignored) {} }

        String stage = authenticated ? "3. config after SIM sign-in" : "1. config without sign-in";
        boolean wantsAttestation = ATTESTATION.matcher(body).find()
                || ATTESTATION.matcher(challenge).find();
        Result r;
        if (code == 200 && version != null && version > 0) {
            r = new Result(code, version, true, "PROVISIONED: the server gave a real RCS config "
                    + "(version " + version + "). Independent RCS is possible on this carrier.");
        } else if (wantsAttestation) {
            r = new Result(code, version, false, "The server wants app/device attestation. "
                    + "That's Google's approved-app gate, which this project won't fake: "
                    + "independent RCS isn't possible on this carrier right now.");
        } else if (code == 200 && version != null) {
            r = new Result(code, version, false, authenticated
                    ? "SIM sign-in worked, but the server still gave no config (version "
                            + version + "). Likely an approved-app or account check."
                    : "Server answered without asking for SIM sign-in, and gave no config "
                            + "(version " + version + ").");
        } else if (code == 401 && authenticated) {
            r = new Result(code, version, false,
                    "The server rejected the SIM sign-in (wrong IMPI form or NAF id?).");
        } else if (code == 403 || code == 511) {
            r = new Result(code, version, false, "Server refused the request (HTTP " + code + ").");
        } else {
            r = new Result(code, version, false, "Unexpected response (HTTP " + code + ").");
        }
        r.stage = stage;
        return r;
    }

    private static HttpURLConnection open(String url, String auth, GbaClient.Opener opener)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) opener.open(new URL(url));
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(20000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "open-rcs/0.1 3gpp-gba");
        if (auth != null) c.setRequestProperty("Authorization", auth);
        return c;
    }

    private static String randomHex() {
        byte[] b = new byte[16];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 0xF, 16))
                          .append(Character.forDigit(x & 0xF, 16));
        return s.toString();
    }
}
