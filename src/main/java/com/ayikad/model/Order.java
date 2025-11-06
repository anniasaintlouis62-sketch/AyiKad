package com.ayikad.model;
import java.util.List;

public class Order {
  public long id;
  public String clientNom, clientTel, adresse, zone;
  public double totalArticles, livraison, totalPayer;
  public String moncashMode; // "sandbox" | "live"
  public List<OrderItem> items;
}