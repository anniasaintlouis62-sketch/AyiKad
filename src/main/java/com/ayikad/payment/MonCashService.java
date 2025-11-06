package com.ayikad.payment;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class MonCashService {
  private final String hostRest;     // REST base
  private final String gatewayBase;  // Redirect base
  private final String clientId;
  private final String clientSecret;

  public MonCashService(String mode, String clientId, String clientSecret) {
    boolean sandbox = "sandbox".equalsIgnoreCase(mode);
    this.hostRest    = sandbox
        ? "https://sandbox.moncashbutton.digicelgroup.com/Api"
        : "https://moncashbutton.digicelgroup.com/Api";
    this.gatewayBase = sandbox
        ? "https://sandbox.moncashbutton.digicelgroup.com/Moncash-middleware"
        : "https://moncashbutton.digicelgroup.com/Moncash-middleware";
    this.clientId = clientId;
    this.clientSecret = clientSecret;
  }

  public String getAccessToken() throws Exception {
    URL url = new URL(hostRest + "/oauth/token");
    String basic = Base64.getEncoder()
        .encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
    String data = "scope=read,write&grant_type=client_credentials";

    HttpURLConnection con = (HttpURLConnection) url.openConnection();
    con.setRequestMethod("POST");
    con.setRequestProperty("Accept", "application/json");
    con.setRequestProperty("Authorization", "Basic " + basic);
    con.setDoOutput(true);
    try (OutputStream os = con.getOutputStream()) {
      os.write(data.getBytes(StandardCharsets.UTF_8));
    }

    String resp = read(con);
    if (con.getResponseCode() / 100 == 2) {
      String token = extractJsonString(resp, "access_token");
      if (token == null) throw new IOException("No access_token");
      return token;
    }
    throw new IOException("Token error " + con.getResponseCode() + ": " + resp);
  }

  /** amount en GDES, orderId = ton ID commande */
  public String createPayment(String accessToken, String orderId, double amount) throws Exception {
    URL url = new URL(hostRest + "/v1/CreatePayment");
    HttpURLConnection con = (HttpURLConnection) url.openConnection();
    con.setRequestMethod("POST");
    con.setRequestProperty("Accept", "application/json");
    con.setRequestProperty("Authorization", "Bearer " + accessToken);
    con.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
    con.setDoOutput(true);
    String body = "{\"amount\":" + amount + ",\"orderId\":\"" + esc(orderId) + "\"}";
    try (OutputStream os = con.getOutputStream()) {
      os.write(body.getBytes(StandardCharsets.UTF_8));
    }

    String resp = read(con);
    if (con.getResponseCode() / 100 == 2) {
      String token = extractNestedToken(resp); // payment_token.token
      if (token == null) throw new IOException("No payment_token");
      return gatewayBase + "/Payment/Redirect?token=" + token;
    }
    throw new IOException("CreatePayment error " + con.getResponseCode() + ": " + resp);
  }

  public PaymentStatus retrieveByOrder(String accessToken, String orderId) throws Exception {
    URL url = new URL(hostRest + "/v1/RetrieveOrderPayment");
    HttpURLConnection con = (HttpURLConnection) url.openConnection();
    con.setRequestMethod("POST");
    con.setRequestProperty("Accept", "application/json");
    con.setRequestProperty("Authorization", "Bearer " + accessToken);
    con.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
    con.setDoOutput(true);
    String body = "{\"orderId\":\"" + esc(orderId) + "\"}";
    try (OutputStream os = con.getOutputStream()) {
      os.write(body.getBytes(StandardCharsets.UTF_8));
    }

    String resp = read(con);
    if (con.getResponseCode() / 100 == 2) {
      String message = extractJsonString(resp, "message"); // "successful"
      String txnId   = extractJsonString(resp, "transaction_id");
      return new PaymentStatus("successful".equalsIgnoreCase(message), txnId, resp);
    }
    return new PaymentStatus(false, null, resp);
  }

  /* ----------------- Utils ----------------- */
  private static String esc(String s) {
    return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private static String read(HttpURLConnection con) throws IOException {
    InputStream in = (con.getResponseCode() / 100 == 2) ? con.getInputStream() : con.getErrorStream();
    try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      StringBuilder sb = new StringBuilder();
      String line;
      while ((line = br.readLine()) != null) sb.append(line);
      return sb.toString();
    }
  }

  private static String extractJsonString(String json, String key) {
    int i = json.indexOf("\"" + key + "\"");
    if (i < 0) return null;
    int c = json.indexOf(':', i);
    int q1 = json.indexOf('"', c + 1);
    int q2 = json.indexOf('"', q1 + 1);
    if (q1 < 0 || q2 < 0) return null;
    return json.substring(q1 + 1, q2);
  }

  private static String extractNestedToken(String json) {
    int i = json.indexOf("\"payment_token\"");
    if (i < 0) return null;
    return extractJsonString(json.substring(i), "token");
  }

  public static class PaymentStatus {
    public final boolean ok;
    public final String txnId;
    public final String raw;
    public PaymentStatus(boolean ok, String txnId, String raw) {
      this.ok = ok; this.txnId = txnId; this.raw = raw;
    }
  }
}