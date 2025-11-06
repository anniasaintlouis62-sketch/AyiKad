package com.ayikad.model;

public class Panier {
  public int id;
  public String nom;
  public String description;
  public double prix;
  public String categorie;
  public String imageUrl;

  public Panier(int id, String nom, String description, double prix, String categorie, String imageUrl) {
    this.id = id; this.nom = nom; this.description = description; this.prix = prix;
    this.categorie = categorie; this.imageUrl = imageUrl;
  }
}
