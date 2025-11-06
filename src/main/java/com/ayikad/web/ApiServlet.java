package com.ayikad.web;

import com.ayikad.dao.*;
import com.ayikad.model.*;
import com.ayikad.payment.MonCashService;

import javax.naming.InitialContext;
import javax.naming.Context;
import javax.sql.DataSource;
import javax.servlet.http.*;
import javax.servlet.*;
import java.io.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.regex.*;

public class ApiServlet extends HttpServlet {
  private PanierDAO panierDao;
  private OrderDAO orderDao;
  private MonCashService moncash;
  private static final double LIVRAISON_FIXE = 500.0;

  @Override public void init() {
    try {
      Context env = (Context) new InitialContext().lookup("java:comp/env");
      DataSource ds = (DataSource) env.lookup("jdbc/ayikadDB");
      panierDao = new JdbcPanierDAO(ds);
      orderDao  = new JdbcOrderDAO(ds);

      ServletContext ctx = getServletContext();
      String mode   = ctx.getInitParameter("moncash.mode");
      String cid    = ctx.getInitParameter("moncash.clientId");
      String secret = ctx.getInitParameter("moncash.clientSecret");
      moncash = new MonCashService(mode, cid, secret);
    } catch(Exception e){
      throw new RuntimeException("Init error: "+e.getMessage(), e);
    }
  }

  private static String esc(String s){ return s==null?"":s.replace("\\","\\\\").replace("\"","\\\""); }
  private static void json(HttpServletResponse resp, String s) throws IOException {
    resp.setContentType("application/json; charset=UTF-8"); resp.getWriter().write(s);
  }
  private static String readBody(HttpServletRequest req) throws IOException {
    try(BufferedReader br = req.getReader()){ return br.lines().collect(Collectors.joining("\n")); }
  }
  private static String extractString(String json, String key){
    int i = json.indexOf("\""+key+"\""); if(i<0) return null;
    int c = json.indexOf(':', i); int q1 = json.indexOf('"', c+1); int q2 = json.indexOf('"', q1+1);
    if(q1<0||q2<0) return null; return json.substring(q1+1, q2);
  }

  @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    String path = req.getPathInfo();
    if ("/health".equals(path)) { json(resp, "{\"ok\":true}"); return; }

    if ("/paniers".equals(path)) {
      String cat = req.getParameter("category");
      try {
        List<Panier> list = (cat==null||cat.isEmpty()) ? panierDao.findAll() : panierDao.findByCategorie(cat);
        StringBuilder sb = new StringBuilder("[");
        for (int i=0;i<list.size();i++){
          Panier p = list.get(i);
          if(i>0) sb.append(',');
          String img = buildImageUrl(req, p.imageUrl);
          sb.append("{\"id\":").append(p.id)
            .append(",\"nom\":\"").append(esc(p.nom)).append("\",")
            .append("\"description\":\"").append(esc(p.description)).append("\",")
            .append("\"prix\":").append(p.prix).append(',')
            .append("\"categorie\":\"").append(esc(p.categorie)).append("\",")
            .append("\"imageUrl\":\"").append(esc(img)).append("\"}");
        }
        sb.append(']');
        json(resp, sb.toString());
      } catch(Exception e){ resp.setStatus(500); json(resp, "{\"error\":\""+esc(e.getMessage())+"\"}"); }
      return;
    }

    if ("/moncash/confirm".equals(path)) { confirmPayment(req, resp); return; }

    resp.setStatus(404); json(resp, "{\"error\":\"GET "+esc(String.valueOf(path))+" inconnu\"}");
  }

  private static String buildImageUrl(HttpServletRequest req, String rel){
    if (rel == null || rel.isEmpty()) return "";
    String lower = rel.toLowerCase();
    if (lower.startsWith("http://") || lower.startsWith("https://")) return rel;
    String norm = rel.replace('\\','/');
    return req.getContextPath() + (norm.startsWith("/") ? "" : "/") + norm;
  }

  @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    String path = req.getPathInfo();
    if ("/orders".equals(path)) { createOrder(req, resp); return; }
    resp.setStatus(404); json(resp, "{\"error\":\"POST "+esc(String.valueOf(path))+" inconnu\"}");
  }

  /* ---------- Création de commande + lien MonCash ---------- */
  private void createOrder(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    try {
      String body = readBody(req);
      // attendu: {"clientNom":"...","clientTel":"...","adresse":"...","zone":"...","items":[{"panierId":1,"qte":2}, ...]}
      Pattern itemPat = Pattern.compile("\\{\\s*\"panierId\"\\s*:\\s*(\\d+)\\s*,\\s*\"qte\"\\s*:\\s*(\\d+)\\s*\\}");
      List<OrderItem> items = new ArrayList<>();
      java.util.regex.Matcher m = itemPat.matcher(body);
      while(m.find()){
        int id = Integer.parseInt(m.group(1));
        int q  = Integer.parseInt(m.group(2));
        Panier p = panierDao.findById(id);
        if(p==null) throw new IllegalArgumentException("Panier introuvable: "+id);
        OrderItem oi = new OrderItem();
        oi.panierId = id; oi.qte = q; oi.prixUnitaire = p.prix;
        items.add(oi);
      }
      String nom = extractString(body,"clientNom");
      String tel = extractString(body,"clientTel");
      String adr = extractString(body,"adresse");
      String zone= extractString(body,"zone");
      if(nom==null||tel==null||adr==null||zone==null||items.isEmpty()) throw new IllegalArgumentException("Champs requis manquants");

      double totalArticles = 0;
      for (OrderItem it: items) totalArticles += it.prixUnitaire * it.qte;
      double livraison = LIVRAISON_FIXE;
      double totalPayer = totalArticles + livraison;

      Order order = new Order();
      order.clientNom = nom; order.clientTel = tel; order.adresse = adr; order.zone = zone;
      order.items = items; order.totalArticles = totalArticles; order.livraison = livraison; order.totalPayer = totalPayer;

      // mode pour tracer sandbox/live
      String mode = getServletContext().getInitParameter("moncash.mode");
      order.moncashMode = mode;

      long orderId = orderDao.insert(order);

      // MonCash: token + CreatePayment
      String access = moncash.getAccessToken();
      String paymentUrl = moncash.createPayment(access, String.valueOf(orderId), totalPayer);

      json(resp, "{\"orderId\":"+orderId+",\"totalArticles\":"+totalArticles+",\"livraison\":"+livraison+",\"totalPayer\":"+totalPayer+",\"paymentUrl\":\""+esc(paymentUrl)+"\"}");
    } catch(Exception e){
      resp.setStatus(400); json(resp, "{\"error\":\""+esc(e.getMessage())+"\"}");
    }
  }

  /* ---------- Confirmation MonCash ---------- */
  private void confirmPayment(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    String orderIdStr = req.getParameter("orderId");
    if(orderIdStr==null){ resp.setStatus(400); json(resp, "{\"error\":\"orderId manquant\"}"); return; }
    try {
      String access = moncash.getAccessToken();
      MonCashService.PaymentStatus st = moncash.retrieveByOrder(access, orderIdStr);
      boolean ok = st.ok;

      if (ok) {
        long orderId = Long.parseLong(orderIdStr);
        String mode = getServletContext().getInitParameter("moncash.mode");
        orderDao.markPaid(orderId, st.txnId, mode);
      }
      json(resp, "{\"ok\":"+ok+",\"transactionId\":\""+esc(st.txnId)+"\"}");
    } catch(Exception e){
      resp.setStatus(500); json(resp, "{\"error\":\""+esc(e.getMessage())+"\"}");
    }
  }
}